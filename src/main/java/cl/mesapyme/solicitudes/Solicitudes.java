package cl.mesapyme.solicitudes;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.JsonNode;

@RestController @RequestMapping("/api")
class Solicitudes {
 final JdbcTemplate db;
 final RestClient cfg;
 Solicitudes(JdbcTemplate db,RestClient.Builder builder,@org.springframework.beans.factory.annotation.Value("${CFG_URL:http://localhost:8081}") String url){
  this.db=db;
  cfg=builder.baseUrl(url).defaultHeader("X-Internal-Key",System.getenv().getOrDefault("INTERNAL_KEY","")).build();
 }
 record Usuario(long id,String nombre,String rol){}
 @GetMapping("/yo") Usuario yo(@RequestHeader("X-Sub") String sub){
  return db.query("select id,nombre,rol from usuario where oidc_sub=? and activo=1",
   (r,i)->new Usuario(r.getLong(1),r.getString(2),r.getString(3)),sub).stream().findFirst().orElseThrow(()->new ResponseStatusException(FORBIDDEN));
 }
 static void permitir(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN);}
 static void validar(boolean ok){if(!ok)throw new ResponseStatusException(BAD_REQUEST);}
 static String texto(JsonNode n,String key,int max){
  String s=n.path(key).asText("").strip(); validar(!s.isEmpty()&&s.length()<=max);return s;
 }
 @GetMapping("/tecnicos") List<Usuario> tecnicos(@RequestHeader("X-Sub") String sub){
  permitir(yo(sub).rol.equals("ADMINISTRADOR"));
  return db.query("select id,nombre,rol from usuario where activo=1 and rol='TECNICO' order by nombre",(r,i)->new Usuario(r.getLong(1),r.getString(2),r.getString(3)));
 }
 @GetMapping("/solicitudes") List<Map<String,Object>> lista(@RequestHeader("X-Sub") String sub){
  Usuario u=yo(sub);
  String filtro=switch(u.rol){case "ADMINISTRADOR"->"1=1";case "TECNICO"->"s.tecnico_id="+u.id;default->"s.solicitante_id="+u.id;};
  var filas=Filas.leer(db,"select s.id,s.titulo,s.descripcion,s.categoria_nombre categoria,s.estado,s.prioridad,s.version,s.impacto,s.urgencia,s.plazo_horas,a.nombre solicitante,t.nombre responsable,s.creada_en fecha,s.vence_en from solicitud s join usuario a on a.id=s.solicitante_id left join usuario t on t.id=s.tecnico_id where "+filtro+" order by s.id desc");
  if(filas.isEmpty())return filas;
  var historial=agrupar("select h.solicitud_id,h.tipo accion,h.motivo detalle,h.creado_en fecha "+
    "from historial h join solicitud s on s.id=h.solicitud_id where "+filtro+" order by h.solicitud_id,h.id");
  var comentarios=agrupar("select c.solicitud_id,u.nombre autor,c.texto,c.creado_en fecha "+
    "from comentario c join usuario u on c.autor_id=u.id join solicitud s on s.id=c.solicitud_id "+
    "where "+filtro+" order by c.solicitud_id,c.id");
  for(var f:filas){
   long id=((Number)f.get("ID")).longValue();
   f.put("HISTORIAL",historial.getOrDefault(id,List.of()));
   f.put("COMENTARIOS",comentarios.getOrDefault(id,List.of()));
  }
  return filas;
 }
 private Map<Long,List<Map<String,Object>>> agrupar(String sql){
  Map<Long,List<Map<String,Object>>> grupos=new HashMap<>();
  for(var fila:Filas.leer(db,sql)){
   long id=((Number)fila.remove("SOLICITUD_ID")).longValue();
   grupos.computeIfAbsent(id,k->new ArrayList<>()).add(fila);
  }
  return grupos;
 }
 JsonNode politica(String prioridad){
  JsonNode p=null;
  for(JsonNode v:cfg.get().uri("/api/politicas").retrieve().body(JsonNode.class))
   if(v.path("PRIORIDAD").asText().equals(prioridad))p=v;
  if(p==null)throw new ResponseStatusException(SERVICE_UNAVAILABLE);return p;
 }
 @PostMapping("/solicitudes") @Transactional
 Map<String,Long> crear(@RequestHeader("X-Sub") String sub,@RequestBody JsonNode datos){
  Usuario u=yo(sub);permitir(u.rol.equals("SOLICITANTE"));
  String titulo=texto(datos,"titulo",150),descripcion=texto(datos,"descripcion",2000);
  long categoria=datos.path("categoria").asLong();validar(categoria>0);
  var c=cfg.get().uri("/api/categorias/{id}",categoria).retrieve().body(JsonNode.class);
  validar(c.path("activa").asBoolean());
  var p=politica("MEDIA");
  var ahora=OffsetDateTime.now(ZoneOffset.UTC);
  var keys=new GeneratedKeyHolder();
  db.update(conn->{
   var ps=conn.prepareStatement("insert into solicitud(titulo,descripcion,solicitante_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(?,?,?,?,?,?,'MEDIA',2,2,?,?,?,'NUEVA',?,?)",new String[]{"ID"});
   int i=1;
   for(Object v:List.of(titulo,descripcion,u.id,categoria,c.get("nombre").asText(),c.get("version").asInt(),p.get("ID").asLong(),p.get("VERSION").asInt(),p.get("HORAS").asInt(),ahora,ahora.plusHours(p.get("HORAS").asInt())))ps.setObject(i++,v);
   return ps;
  },keys);
  long id=keys.getKey().longValue(); registrar(id,u,1,"Crear",titulo);
  return Map.of("id",id);
 }
 void registrar(long id,Usuario u,long version,String accion,String detalle){
  db.update("insert into historial(solicitud_id,actor_id,tipo,motivo) values(?,?,?,?)",id,u.id,accion,detalle);
  db.update("insert into outbox(event_id,solicitud_id,aggregate_version,tipo,dedup_key,payload) values(?,?,?,?,?,?)",UUID.randomUUID().toString(),id,version,accion,id+"-"+version,"{\"id\":"+id+"}");
 }
 @PostMapping("/solicitudes/{id}") @Transactional
 void cambiar(@RequestHeader("X-Sub") String sub,@PathVariable long id,@RequestBody JsonNode d){
  Usuario u=yo(sub);
  var filas=Filas.leer(db,"select id,estado,version,solicitante_id,tecnico_id,creada_en from solicitud where id=? for update",id);
  if(filas.isEmpty())throw new ResponseStatusException(NOT_FOUND);
  var f=filas.get(0);
  boolean propio=u.rol.equals("SOLICITANTE")&&((Number)f.get("SOLICITANTE_ID")).longValue()==u.id;
  boolean tecnico=u.rol.equals("TECNICO")&&f.get("TECNICO_ID") instanceof Number n&&n.longValue()==u.id;
  boolean admin=u.rol.equals("ADMINISTRADOR");
  permitir(propio||tecnico||admin);
  long v=((Number)f.get("VERSION")).longValue();
  if(v!=d.path("version").asLong())throw new ResponseStatusException(CONFLICT);
  String estado=(String)f.get("ESTADO"),accion=texto(d,"accion",30),detalle=u.nombre;
  boolean pendiente=List.of("NUEVA","ASIGNADA").contains(estado);
  boolean atendiendo=List.of("EN_ATENCION","ESPERA_ANTECEDENTES").contains(estado);
  switch(accion){
   case "Editar","Cancelar"->{
    permitir(propio);validar(pendiente);detalle=texto(d,"texto",2000);
    if(accion.equals("Editar"))db.update("update solicitud set descripcion=? where id=?",detalle,id);
    else estado="CANCELADA";
   }
   case "Clasificar"->{
    permitir(admin);validar(pendiente||atendiendo);
    int a=d.path("impacto").asInt(),b=d.path("urgencia").asInt();
    validar(a>=1&&a<=3&&b>=1&&b<=3);
    long t=d.path("tecnico").asLong();
    var elegido=tecnicos(sub).stream().filter(x->x.id==t).findFirst().orElseThrow(()->new ResponseStatusException(BAD_REQUEST));
    String pr=a*b==9?"CRITICA":a*b>=6?"ALTA":a*b>=3?"MEDIA":"BAJA";
    var p=politica(pr);int horas=p.get("HORAS").asInt();
    var inicio=db.queryForObject("select creada_en from solicitud where id=?",OffsetDateTime.class,id);
    db.update("update solicitud set tecnico_id=?,prioridad=?,impacto=?,urgencia=?,politica_id=?,politica_version=?,plazo_horas=?,vence_en=? where id=?",t,pr,a,b,p.get("ID").asLong(),p.get("VERSION").asInt(),horas,inicio.plusHours(horas),id);
    detalle=pr+" ("+a+" × "+b+") · "+elegido.nombre+" · "+texto(d,"texto",500)+" · "+u.nombre;
    if(pendiente)estado="ASIGNADA";
   }
   case "Atender"->{permitir(tecnico);validar(estado.equals("ASIGNADA"));estado="EN_ATENCION";db.update("update solicitud set inicio_atencion_en=CURRENT_TIMESTAMP where id=?",id);}
   case "Actividad"->{permitir(tecnico);validar(atendiendo);detalle=texto(d,"texto",1000)+" · "+u.nombre;}
   case "Comentario","Antecedentes"->{
    validar(pendiente||atendiendo);
    if(accion.equals("Antecedentes")){permitir(tecnico);validar(atendiendo);estado="ESPERA_ANTECEDENTES";}
    if(propio&&estado.equals("ESPERA_ANTECEDENTES"))estado="EN_ATENCION";
    db.update("insert into comentario(solicitud_id,autor_id,texto) values(?,?,?)",id,u.id,texto(d,"texto",2000));
   }
   case "Resolver"->{
    permitir(tecnico);validar(atendiendo);
    String dx=texto(d,"diagnostico",1000),sol=texto(d,"solucion",1000);
    detalle="Diagnóstico: "+dx+" · Solución: "+sol;validar(detalle.length()<=2000);
    db.update("insert into resolucion(solicitud_id,tecnico_id,diagnostico,solucion) values(?,?,?,?)",id,u.id,dx,sol);
    db.update("update solicitud set resuelta_en=CURRENT_TIMESTAMP where id=?",id);estado="RESUELTA";
   }
   case "Confirmar","Reabrir"->{
    permitir(propio);validar(estado.equals("RESUELTA"));
    boolean reabrir=accion.equals("Reabrir");if(reabrir)detalle=texto(d,"texto",1000);
    db.update("insert into decision_solucion(resolucion_id,solicitante_id,decision,motivo) select max(id),?,?,? from resolucion where solicitud_id=?",u.id,accion.toUpperCase(Locale.ROOT),detalle,id);
    db.update(reabrir?"update solicitud set resuelta_en=null where id=?":"update solicitud set cerrada_en=CURRENT_TIMESTAMP where id=?",id);
    estado=reabrir?"EN_ATENCION":"CERRADA";
   }
   default->throw new ResponseStatusException(BAD_REQUEST);
  }
  db.update("update solicitud set estado=?,version=version+1 where id=?",estado,id);
  registrar(id,u,v+1,accion,detalle);
 }
}

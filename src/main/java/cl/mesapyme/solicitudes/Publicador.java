package cl.mesapyme.solicitudes;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import java.time.*;
import java.util.*;
@Component @Profile("oracle")
class Publicador {
 final JdbcTemplate db;
 final RestClient seg;
 @org.springframework.beans.factory.annotation.Autowired
 Publicador(JdbcTemplate db){this(db,RestClient.builder().baseUrl(System.getenv("SEG_URL")).defaultHeader("X-Internal-Key",System.getenv("INTERNAL_KEY")).build());}
 Publicador(JdbcTemplate db,RestClient seg){this.db=db;this.seg=seg;}
 @Scheduled(fixedDelay=15000)
 void publicar(){
  var pendientes=db.queryForList("select event_id,solicitud_id from outbox where estado<>'PUBLICADO' and disponible_en<=CURRENT_TIMESTAMP order by creado_en fetch first 50 rows only");
  for(var e:pendientes){
   Object id=e.get("EVENT_ID");
   try {
    var datos=db.queryForMap("select s.id,s.titulo,u.oidc_sub titular,t.oidc_sub tecnico,t.nombre responsable,s.categoria_nombre categoria,s.prioridad,s.estado,s.version from solicitud s join usuario u on u.id=s.solicitante_id left join usuario t on t.id=s.tecnico_id where s.id=?",e.get("SOLICITUD_ID"));
    for(String campo:List.of("creada_en","vence_en","resuelta_en")){
     var fecha=db.queryForObject("select "+campo+" from solicitud where id=? and version=?",OffsetDateTime.class,datos.get("ID"),datos.get("VERSION"));
     if(fecha!=null)datos.put(campo,fecha.toString());
    }
    datos.put("evento",id);
    seg.post().uri("/api/eventos").body(datos).retrieve().toBodilessEntity();
    db.update("update outbox set estado='PUBLICADO',publicado_en=CURRENT_TIMESTAMP,ultimo_error=null where event_id=?",id);
   }catch(Exception ex){
    db.update("update outbox set estado='FALLIDO',intentos=intentos+1,disponible_en=?,ultimo_error=? where event_id=?",OffsetDateTime.now().plusSeconds(30),ex.getClass().getSimpleName(),id);
   }
  }
 }
}

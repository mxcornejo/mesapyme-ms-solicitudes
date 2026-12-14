package cl.mesapyme.solicitudes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@org.springframework.transaction.annotation.Transactional
class AltaTest {
 @Autowired JdbcTemplate db;
 @Test void crearAsignar() throws Exception {
  var builder=RestClient.builder();
  var mock=MockRestServiceServer.bindTo(builder).build();
  mock.expect(requestTo("http://cfg/api/categorias/1")).andRespond(withSuccess("""
   {"nombre":"Accesos","version":1,"activa":true}
   """,MediaType.APPLICATION_JSON));
  for(int i=0;i<2;i++)mock.expect(requestTo("http://cfg/api/politicas")).andRespond(withSuccess("""
   [{"ID":2,"PRIORIDAD":"MEDIA","HORAS":24,"VERSION":1},{"ID":4,"PRIORIDAD":"CRITICA","HORAS":4,"VERSION":1}]
   """,MediaType.APPLICATION_JSON));
  var api=new Solicitudes(db,builder,"http://cfg");
  var mapper=new ObjectMapper();
  var id=api.crear("demo|solicitante",mapper.readTree("""
   {"titulo":"Correo","descripcion":"No puedo entrar","categoria":1}
   """)).get("id");
  api.cambiar("demo|admin",id,mapper.readTree("""
   {"accion":"Clasificar","version":1,"tecnico":2,"impacto":3,"urgencia":3,"texto":"Ventas detenidas"}
   """));
  var caso=api.lista("demo|tecnico").get(0);
  assertEquals("ASIGNADA",caso.get("ESTADO"));
  assertEquals("CRITICA",caso.get("PRIORIDAD"));
  assertEquals(4,((Number)caso.get("PLAZO_HORAS")).intValue());
  mock.verify();
 }
 @Test void conservaVencimientosPorVersion() throws Exception {
  var builder=RestClient.builder();
  var mock=MockRestServiceServer.bindTo(builder).build();
  for(int i=1;i<=2;i++){
   mock.expect(requestTo("http://cfg/api/categorias/1")).andRespond(withSuccess("""
    {"nombre":"Accesos","version":1,"activa":true}
    """,MediaType.APPLICATION_JSON));
   mock.expect(requestTo("http://cfg/api/politicas")).andRespond(withSuccess("""
    [{"ID":1,"PRIORIDAD":"MEDIA","HORAS":4,"VERSION":1}%s]
    """.formatted(i==1?"":",{\"ID\":2,\"PRIORIDAD\":\"MEDIA\",\"HORAS\":6,\"VERSION\":2}"),MediaType.APPLICATION_JSON));
  }
  var api=new Solicitudes(db,builder,"http://cfg");
  var ids=new long[2];
  for(int i=0;i<2;i++)ids[i]=api.crear("demo|solicitante",new ObjectMapper().readTree("""
   {"titulo":"Plazos","descripcion":"Prueba de versiones","categoria":1}
   """)).get("id");
  for(int i=0;i<2;i++){
   var row=db.queryForMap("select politica_version,creada_en,vence_en from solicitud where id=?",ids[i]);
   assertEquals(i+1,((Number)row.get("POLITICA_VERSION")).intValue());
   assertEquals(java.time.Duration.ofHours(4+2*i),java.time.Duration.between(
    (java.time.OffsetDateTime)row.get("CREADA_EN"),(java.time.OffsetDateTime)row.get("VENCE_EN")));
  }
  mock.verify();
 }
 @Test void reasignarTrasladaLaSolicitudYConservaMotivo() throws Exception {
  db.update("insert into usuario(id,oidc_sub,nombre,rol) values(944,'demo|t2','Segundo','TECNICO')");
  var builder=RestClient.builder();
  var mock=MockRestServiceServer.bindTo(builder).build();
  mock.expect(requestTo("http://cfg/api/categorias/1")).andRespond(withSuccess("""
   {"nombre":"Accesos","version":1,"activa":true}
   """,MediaType.APPLICATION_JSON));
  for(int i=0;i<3;i++)mock.expect(requestTo("http://cfg/api/politicas")).andRespond(withSuccess("""
   [{"ID":1,"PRIORIDAD":"MEDIA","HORAS":24,"VERSION":1}]
   """,MediaType.APPLICATION_JSON));
  var api=new Solicitudes(db,builder,"http://cfg");
  var mapper=new ObjectMapper();
  var id=api.crear("demo|solicitante",mapper.readTree("""
   {"titulo":"Soporte","descripcion":"Prueba de turnos","categoria":1}
   """)).get("id");
  for(int i=1;i<=2;i++){
   api.cambiar("demo|admin",id,mapper.readTree("""
    {"accion":"Clasificar","version":%d,"tecnico":%d,"impacto":2,"urgencia":2,"texto":"Turno %d"}
    """.formatted(i,i==1?2:944,i)));
   assertEquals(i==1,api.lista("demo|tecnico").stream().anyMatch(f->((Number)f.get("ID")).longValue()==id));
   assertEquals(i==2,api.lista("demo|t2").stream().anyMatch(f->((Number)f.get("ID")).longValue()==id));
  }
  assertEquals(1,db.queryForObject("select count(*) from historial where solicitud_id=? and motivo like '%Turno 2%'",Integer.class,id));
  mock.verify();
 }
}

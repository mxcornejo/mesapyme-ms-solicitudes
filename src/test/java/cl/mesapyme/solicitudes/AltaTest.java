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
}

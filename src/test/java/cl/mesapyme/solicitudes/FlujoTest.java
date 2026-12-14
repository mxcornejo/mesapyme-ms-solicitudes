package cl.mesapyme.solicitudes;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.server.ResponseStatusException;
@org.springframework.transaction.annotation.Transactional
@SpringBootTest
class FlujoTest {
 @Autowired JdbcTemplate db;
 @Autowired Solicitudes api;
 @Test void ciclo() throws Exception {
  db.update("insert into solicitud(id,titulo,descripcion,solicitante_id,tecnico_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(55,'Acceso','Error',1,2,1,'Redes',1,'MEDIA',2,2,1,1,24,'ASIGNADA',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
  var json=new ObjectMapper();
  String t="demo|tecnico",s="demo|solicitante";
  var iniciar=json.readTree("{\"version\":1,\"accion\":\"Atender\"}");
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.cambiar(s,55,iniciar)).getStatusCode().value());
  api.cambiar(t,55,iniciar);
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.cambiar(t,55,iniciar)).getStatusCode().value());
  api.cambiar(t,55,json.readTree("{\"version\":2,\"accion\":\"Resolver\",\"diagnostico\":\"Perfil\",\"solucion\":\"Alta\"}"));
  api.cambiar(s,55,json.readTree("{\"version\":3,\"accion\":\"Confirmar\"}"));
  assertEquals("CERRADA",api.lista(s).get(0).get("ESTADO"));
  assertEquals(3,db.queryForObject("select count(*) from outbox",Integer.class));
 }
}

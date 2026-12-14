package cl.mesapyme.solicitudes;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AutorizacionTest {
 @Autowired JdbcTemplate db;
 @Autowired Solicitudes api;
 final ObjectMapper json = new ObjectMapper();

 @BeforeEach void preparar() {
  db.update("insert into usuario(oidc_sub,nombre,rol) values ('demo|otro','Otro solicitante','SOLICITANTE')");
  db.update("insert into solicitud(id,titulo,descripcion,solicitante_id,tecnico_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(91,'Prueba','Descripcion original',1,2,1,'Redes',1,'MEDIA',2,2,1,1,24,'EN_ATENCION',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
 }

 @Test void listadoOcultaSolicitudesDeOtroUsuario() {
  assertTrue(api.lista("demo|otro").stream().noneMatch(f -> ((Number)f.get("ID")).longValue() == 91));
  assertTrue(api.lista("demo|solicitante").stream().anyMatch(f -> ((Number)f.get("ID")).longValue() == 91));
 }

 @Test void otroSolicitanteNoPuedeEditarNiComentar() throws Exception {
  for (String accion : new String[]{"Editar", "Comentario"}) {
   var body = json.readTree("{\"version\":1,\"accion\":\"" + accion + "\",\"texto\":\"Texto no autorizado\"}");
   assertEquals(403, assertThrows(ResponseStatusException.class, () -> api.cambiar("demo|otro",91,body)).getStatusCode().value());
  }
  assertEquals("Descripcion original", db.queryForObject("select descripcion from solicitud where id=91",String.class));
  assertEquals(0, db.queryForObject("select count(*) from comentario where solicitud_id=91",Integer.class));
 }

 @Test void solicitanteNoPuedeClasificarNiResolver() throws Exception {
  for (String accion : new String[]{"Clasificar", "Resolver"}) {
   var body = json.readTree("{\"version\":1,\"accion\":\"" + accion + "\",\"texto\":\"Prueba\",\"diagnostico\":\"Prueba\",\"solucion\":\"Prueba\",\"impacto\":3,\"urgencia\":3,\"tecnico\":2}");
   assertEquals(403, assertThrows(ResponseStatusException.class, () -> api.cambiar("demo|solicitante",91,body)).getStatusCode().value());
  }
  assertEquals("EN_ATENCION", db.queryForObject("select estado from solicitud where id=91",String.class));
  assertEquals(1, db.queryForObject("select version from solicitud where id=91",Integer.class));
 }

 @Test void propietarioNoPuedeEditarCasoEnAtencion() throws Exception {
  var body = json.readTree("{\"version\":1,\"accion\":\"Editar\",\"texto\":\"Modificacion tardia\"}");
  assertEquals(400, assertThrows(ResponseStatusException.class, () -> api.cambiar("demo|solicitante",91,body)).getStatusCode().value());
  assertEquals("Descripcion original", db.queryForObject("select descripcion from solicitud where id=91",String.class));
 }
}

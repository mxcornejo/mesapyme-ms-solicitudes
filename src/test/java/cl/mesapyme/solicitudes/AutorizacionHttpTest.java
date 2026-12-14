package cl.mesapyme.solicitudes;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Prueba el controlador HTTP local con identidades simuladas; el filtro interno se prueba aparte. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:autorizacion_http;MODE=Oracle;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc(addFilters = false)
@Transactional
class AutorizacionHttpTest {
 @Autowired MockMvc mvc;
 @Autowired JdbcTemplate db;

 @BeforeEach void preparar() {
  db.update("insert into usuario(oidc_sub,nombre,rol) values ('demo|otro-http','Otro solicitante','SOLICITANTE')");
  db.update("insert into solicitud(id,titulo,descripcion,solicitante_id,tecnico_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(92,'Solicitud privada','Descripcion privada',1,2,1,'Redes',1,'MEDIA',2,2,1,1,24,'EN_ATENCION',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
 }

 @Test void listadoAjenoNoExponeDatos() throws Exception {
  mvc.perform(get("/api/solicitudes").header("X-Sub","demo|otro-http"))
   .andExpect(status().isOk()).andExpect(content().string(not(containsString("Solicitud privada"))));
  mvc.perform(get("/api/solicitudes").header("X-Sub","demo|solicitante"))
   .andExpect(status().isOk()).andExpect(content().string(containsString("Solicitud privada")));
 }

 @Test void rechazaComentarioDeSolicitanteAjeno() throws Exception {
  mvc.perform(post("/api/solicitudes/92").header("X-Sub","demo|otro-http").contentType(MediaType.APPLICATION_JSON)
   .content("{\"version\":1,\"accion\":\"Comentario\",\"texto\":\"Intento ajeno\"}"))
   .andExpect(status().isForbidden());
 }

 @Test void rechazaResolucionDeSolicitante() throws Exception {
  mvc.perform(post("/api/solicitudes/92").header("X-Sub","demo|solicitante").contentType(MediaType.APPLICATION_JSON)
   .content("{\"version\":1,\"accion\":\"Resolver\",\"diagnostico\":\"x\",\"solucion\":\"x\"}"))
   .andExpect(status().isForbidden());
 }

 @Test void rechazaEdicionTardiaDelPropietario() throws Exception {
  mvc.perform(post("/api/solicitudes/92").header("X-Sub","demo|solicitante").contentType(MediaType.APPLICATION_JSON)
   .content("{\"version\":1,\"accion\":\"Editar\",\"texto\":\"Modificacion tardia\"}"))
   .andExpect(status().isBadRequest());
 }
}

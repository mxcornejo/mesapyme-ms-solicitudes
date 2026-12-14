package cl.mesapyme.solicitudes;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@SpringBootTest
@Transactional
class PublicadorTest {
 @Autowired JdbcTemplate db;

 @Test void reintentaTras503ConMismoEventoYSinDuplicar() {
  db.update("insert into solicitud(id,titulo,descripcion,solicitante_id,tecnico_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(938,'Prueba','Origen',1,2,1,'Redes',1,'MEDIA',2,2,1,1,24,'EN_ATENCION',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
  db.update("insert into outbox(event_id,solicitud_id,aggregate_version,tipo,dedup_key,payload) values('cp38',938,1,'Crear','938-1','{}')");
  var builder=RestClient.builder().baseUrl("https://seguimiento.invalid");
  var server=MockRestServiceServer.bindTo(builder).build();
  for(int i=0;i<2;i++) {
   server.expect(requestTo("https://seguimiento.invalid/api/eventos"))
     .andExpect(jsonPath("$.evento").value("cp38"))
     .andExpect(jsonPath("$.ID").value(938))
     .andRespond(i==0 ? withServiceUnavailable() : withSuccess());
  }
  var pub=new Publicador(db,builder.build());
  pub.publicar();
  assertEquals(1,db.queryForObject("select count(*) from outbox where event_id='cp38' and estado='FALLIDO' and intentos=1 and ultimo_error is not null and disponible_en>CURRENT_TIMESTAMP and publicado_en is null",Integer.class));
  pub.publicar();
  assertEquals("FALLIDO",db.queryForObject("select estado from outbox where event_id='cp38'",String.class));
  db.update("update outbox set disponible_en=CURRENT_TIMESTAMP where event_id='cp38'");
  pub.publicar();
  pub.publicar();
  server.verify();
  assertEquals(1,db.queryForObject("select count(*) from outbox where event_id='cp38' and estado='PUBLICADO' and intentos=1 and ultimo_error is null and publicado_en is not null",Integer.class));
 }
}

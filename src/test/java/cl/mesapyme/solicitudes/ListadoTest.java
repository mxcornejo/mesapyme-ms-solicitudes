package cl.mesapyme.solicitudes;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ListadoTest {
 @Autowired JdbcTemplate db;
 @Test void veinteSolicitudesOrdenadasSinCruzarComentarios() {
  class Contador extends JdbcTemplate {
   int total;
   Contador(){super(Objects.requireNonNull(db.getDataSource()));}
   @Override public <T> List<T> query(String sql, RowMapper<T> mapper,Object... args) {
    total++;
    return super.query(sql,mapper,args);
   }
  }
  var contador=new Contador();
  var api=new Solicitudes(contador,RestClient.builder(),"https://prueba.invalid");
  db.update("insert into usuario(id,oidc_sub,nombre,rol) values (941,'otro-941','Otro','SOLICITANTE')");
  for(int i=0;i<=20;i++){
   long id=950+i;
   db.update("insert into solicitud(id,titulo,descripcion,solicitante_id,tecnico_id,categoria_id,categoria_nombre,categoria_version,prioridad,impacto,urgencia,politica_id,politica_version,plazo_horas,estado,creada_en,vence_en) values(?,'Prueba','Origen',?,2,1,'Redes',1,'MEDIA',2,2,1,1,24,'EN_ATENCION',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",id,i==20?941:1);
   for(int j=0;j<2;j++){
    db.update("insert into historial(solicitud_id,actor_id,tipo,motivo) values(?,2,'Editar',?)",id,id+"-"+j);
    db.update("insert into comentario(solicitud_id,autor_id,texto) values(?,2,?)",id,id+"-"+j);
   }
  }
  var lista=api.lista("demo|solicitante");
  System.out.println("CONSULTAS_LISTADO="+contador.total);
  assertEquals(20,lista.size());
  for(int i=0;i<20;i++){
   var f=lista.get(i);
   long id=969-i;
   assertEquals(id,((Number)f.get("ID")).longValue());
   for(String campo:List.of("HISTORIAL","COMENTARIOS")){
    var datos=(List<?>)f.get(campo);
    assertEquals(2,datos.size());
    for(int j=0;j<2;j++){
     var item=(Map<?,?>)datos.get(j);
     assertFalse(item.containsKey("SOLICITUD_ID"));
     assertEquals(id+"-"+j,item.get(campo.equals("HISTORIAL")?"DETALLE":"TEXTO"));
    }
   }
  }
  assertEquals(4,contador.total);
 }
}

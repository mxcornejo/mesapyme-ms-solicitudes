package cl.mesapyme.solicitudes;
import org.springframework.jdbc.core.*;
import java.util.*;
import java.time.OffsetDateTime;
import java.sql.Types;
final class Filas {
 static List<Map<String,Object>> leer(JdbcTemplate db,String sql,Object... params){
  return db.query(sql,(rs,i)->{
   Map<String,Object> m=new LinkedHashMap<>();
   var meta=rs.getMetaData();
   for(int k=1;k<=meta.getColumnCount();k++){
    int tipo=meta.getColumnType(k);
    Object value=(tipo==Types.TIMESTAMP_WITH_TIMEZONE || tipo==-101)
      ?rs.getObject(k,OffsetDateTime.class):rs.getObject(k);
    m.put(meta.getColumnLabel(k).toUpperCase(Locale.ROOT),value);
   }
   return m;
  },params);
 }
}

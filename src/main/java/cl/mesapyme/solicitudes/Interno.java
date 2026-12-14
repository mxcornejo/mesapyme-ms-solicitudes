package cl.mesapyme.solicitudes;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.security.MessageDigest;
import static java.nio.charset.StandardCharsets.UTF_8;
@Component
class Interno extends OncePerRequestFilter {
 protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws IOException,ServletException {
  String key=System.getenv("INTERNAL_KEY"), input=req.getHeader("X-Internal-Key");
  if(key==null || key.length()<32 || input==null || !MessageDigest.isEqual(key.getBytes(UTF_8),input.getBytes(UTF_8))) {
   res.sendError(403); return;
  }
  chain.doFilter(req,res);
 }
}

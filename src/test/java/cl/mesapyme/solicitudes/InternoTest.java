package cl.mesapyme.solicitudes;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class InternoTest {
 private static final String TEST_KEY = "mesapyme-test-internal-key-1234567890";

 private MockHttpServletResponse ejecutar(String clave, MockFilterChain chain) throws Exception {
  var request = new MockHttpServletRequest("GET", "/api/solicitudes");
  if (clave != null) request.addHeader("X-Internal-Key", clave);
  var response = new MockHttpServletResponse();
  new Interno().doFilter(request, response, chain);
  return response;
 }

 @Test void rechazaClaveAusente() throws Exception {
  var chain = new MockFilterChain();
  assertEquals(403, ejecutar(null, chain).getStatus());
  assertNull(chain.getRequest());
 }

 @Test void rechazaClaveIncorrecta() throws Exception {
  var chain = new MockFilterChain();
  assertEquals(403, ejecutar("clave-incorrecta", chain).getStatus());
  assertNull(chain.getRequest());
 }

 @Test void permiteClaveCorrectaConfiguradaParaLaPrueba() throws Exception {
  assumeTrue(TEST_KEY.equals(System.getenv("INTERNAL_KEY")),
    "Ejecutar con INTERNAL_KEY de prueba para verificar la vía autorizada");
  var chain = new MockFilterChain();
  assertEquals(200, ejecutar(TEST_KEY, chain).getStatus());
  assertNotNull(chain.getRequest());
 }
}

package cl.surfreport.chat;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;

@QuarkusTest
class ChatResourceTest {
    @Test
    void testHelloEndpoint() {
        given()
          .contentType("application/json")
          .body("{\"message\":\"\"}")
          .when().post("/chat")
          .then()
             .statusCode(400)
             .body("answer", is("Escribe un mensaje."));
    }

}
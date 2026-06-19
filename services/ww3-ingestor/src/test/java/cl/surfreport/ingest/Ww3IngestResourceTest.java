package cl.surfreport.ingest;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;

@QuarkusTest
class Ww3IngestResourceTest {
    @Test
    void testHelloEndpoint() {
        given()
          .when().get("/ingest")
          .then()
             .statusCode(200)
             .body("status", is("ok"));
    }

}
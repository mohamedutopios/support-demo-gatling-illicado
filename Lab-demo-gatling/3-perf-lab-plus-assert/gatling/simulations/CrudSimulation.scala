import io.gatling.core.Predef._
import io.gatling.http.Predef._
import scala.concurrent.duration._
import java.util.concurrent.ThreadLocalRandom

class CrudSimulation extends Simulation {

  val httpProtocol = http
    .baseUrl("http://api:8080")
    .acceptHeader("application/json")
    .contentTypeHeader("application/json")

  val feeder = Iterator.continually(Map(
    "name" -> s"item-${ThreadLocalRandom.current().nextInt(100000)}",
    "price" -> (Math.round(ThreadLocalRandom.current().nextDouble(1, 1000)*100.0)/100.0).toString
  ))

  val create = exec(feed(feeder))
    .exec(
      http("CreateProduct")
        .post("/api/products")
        .body(StringBody("""{ "name": "${name}", "price": ${price} }"""))
        .check(status.is(201))
        .check(jsonPath("$.id").saveAs("prodId"))
    )

  val readList = exec(
    http("ListProducts").get("/api/products?limit=20")
      .check(status.is(200))
  )

  val readOne = exec(
    http("GetProduct").get("/api/products/${prodId}")
      .check(status.in(200,404))
  )

  val update = exec(feed(feeder))
    .exec(
      http("UpdateProduct")
        .put("/api/products/${prodId}")
        .body(StringBody("""{ "name": "${name}" }"""))
        .check(status.in(200,404))
    )

  val delete = exec(
    http("DeleteProduct")
      .delete("/api/products/${prodId}")
      .check(status.in(204,404))
  )

  val scn = scenario("CRUD Products")
    .exec(create)
    .pause(200.milliseconds, 800.milliseconds)
    .exec(readList)
    .pause(100.milliseconds, 500.milliseconds)
    .exec(readOne)
    .pause(100.milliseconds, 400.milliseconds)
    .exec(update)
    .pause(100.milliseconds, 400.milliseconds)
    .exec(delete)

  setUp(
  crud.inject(
    rampUsersPerSec(5).to(50).during(1.minute),    
    constantUsersPerSec(50).during(5.minutes),     
    rampUsersPerSec(50).to(200).during(3.minutes), 
    constantUsersPerSec(150).during(10.minutes)    
  )
).protocols(httpProtocol)
 .assertions(
   global.responseTime.percentile3.lt(800),       // SLA p95 < 800 ms
   global.responseTime.mean.lt(500),              // SLO moyenne < 500 ms
   global.responseTime.max.lt(2000),              // SLA hard limit < 2s
   global.successfulRequests.percent.gt(98),      // SLA taux de succès > 98 %
   global.requestsPerSec.gt(50),                  // débit min attendu
   details("CreateProduct").responseTime.mean.lt(600), // SLA spécifique à POST
   details("GetProduct").failedRequests.percent.lt(5)  // tolérance max sur 404
 )

}
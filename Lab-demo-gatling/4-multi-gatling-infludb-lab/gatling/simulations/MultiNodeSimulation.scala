import io.gatling.core.Predef._
import io.gatling.http.Predef._
import scala.concurrent.duration._

class MultiNodeSimulation extends Simulation {

  val httpProtocol = http
    .baseUrl("https://jsonplaceholder.typicode.com")

  val scn = scenario("MultiNodeLoad")
    .exec(http("GetPosts").get("/posts"))
    .pause(1)

  setUp(
    scn.inject(
      rampUsers(2000).during(2.minutes) // Chaque node = 2000 users
    )
  ).protocols(httpProtocol)
}
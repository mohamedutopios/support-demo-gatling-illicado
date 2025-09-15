// Import des librairies de Gatling et Scala nécessaires
import io.gatling.core.Predef._         // DSL de base Gatling (Simulation, scenario, exec, pause, etc.)
import io.gatling.http.Predef._         // DSL HTTP (http, get, post, put, delete, checks)
import scala.concurrent.duration._      // Pour utiliser .seconds, .minutes, .milliseconds
import java.util.concurrent.ThreadLocalRandom  // Génération aléatoire thread-safe

// Déclaration de la simulation Gatling
class CrudSimulation extends Simulation {

  // Configuration du protocole HTTP utilisé par la simulation
  val httpProtocol = http
    .baseUrl("http://api:8080")                 // L’API cible (ici, conteneur "api" exposé sur 8080)
    .acceptHeader("application/json")           // Tous les appels acceptent du JSON
    .contentTypeHeader("application/json")      // Tous les corps envoyés sont en JSON

  // Générateur de données (feeder) pour créer des produits aléatoires
  val feeder = Iterator.continually(Map(
    "name" -> s"item-${ThreadLocalRandom.current().nextInt(100000)}", // Nom unique aléatoire
    "price" -> (Math.round(ThreadLocalRandom.current().nextDouble(1, 1000)*100.0)/100.0).toString // Prix aléatoire entre 1 et 1000
  ))

  // Étape 1 : Création d’un produit
  val create = exec(feed(feeder))                // Injecte des valeurs du feeder dans la session
    .exec(
      http("CreateProduct")                      // Nom de la requête (visible dans le rapport)
        .post("/api/products")                   // Endpoint POST
        .body(StringBody("""{ "name": "${name}", "price": ${price} }""")) // Corps JSON avec variables
        .check(status.is(201))                   // Vérifie que la réponse est 201 Created
        .check(jsonPath("$.id").saveAs("prodId"))// Sauvegarde l'id du produit pour les étapes suivantes
    )

  // Étape 2 : Récupération de la liste des produits
  val readList = exec(
    http("ListProducts").get("/api/products?limit=20") // GET liste limitée à 20 produits
      .check(status.is(200))                           // Vérifie que le statut est 200 OK
  )

  // Étape 3 : Lecture d’un produit par son ID
  val readOne = exec(
    http("GetProduct").get("/api/products/${prodId}")  // GET produit par ID récupéré précédemment
      .check(status.in(200,404))                       // Vérifie que le produit existe (200) ou pas (404)
  )

  // Étape 4 : Mise à jour d’un produit
  val update = exec(feed(feeder))                      // Nouveau nom aléatoire
    .exec(
      http("UpdateProduct")
        .put("/api/products/${prodId}")                // PUT sur le produit créé
        .body(StringBody("""{ "name": "${name}" }""")) // Met à jour uniquement le nom
        .check(status.in(200,404))                     // Vérifie 200 (OK) ou 404 (Not Found)
    )

  // Étape 5 : Suppression du produit
  val delete = exec(
    http("DeleteProduct")
      .delete("/api/products/${prodId}")               // DELETE produit par ID
      .check(status.in(204,404))                       // Vérifie 204 (No Content) ou 404
  )

  // Définition du scénario CRUD complet
  val scn = scenario("CRUD Products")
    .exec(create)                                      // Create
    .pause(200.milliseconds, 800.milliseconds)         // Pause aléatoire entre 200 et 800 ms
    .exec(readList)                                    // List
    .pause(100.milliseconds, 500.milliseconds)         // Pause entre 100 et 500 ms
    .exec(readOne)                                     // Get by ID
    .pause(100.milliseconds, 400.milliseconds)
    .exec(update)                                      // Update
    .pause(100.milliseconds, 400.milliseconds)
    .exec(delete)                                      // Delete

  // Injection de charge et assertions
  setUp(
    scn.inject(
      rampUsersPerSec(5).to(50).during(1.minute),    // Phase 1 : montée progressive de 5 → 50 users/sec sur 1 min
      constantUsersPerSec(50).during(2.minutes),     // Phase 2 : plateau stable 50 users/sec pendant 2 min
      rampUsersPerSec(50).to(150).during(1.minute),  // Phase 3 : montée jusqu’à 150 users/sec sur 1 min
      constantUsersPerSec(150).during(1.minutes)     // Phase 4 : plateau à 150 users/sec pendant 1 min
    )
  ).protocols(httpProtocol)                           // Utilise la config HTTP définie plus haut
   .assertions(
     global.responseTime.percentile3.lt(800),         // Assertion : 95e percentile < 800 ms
     global.successfulRequests.percent.gt(98)         // Assertion : au moins 98 % des requêtes réussies
   )
}

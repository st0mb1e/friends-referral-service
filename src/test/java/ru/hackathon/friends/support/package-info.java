/**
 * Общий стенд интеграционных тестов: настоящий HTTP и настоящая PostgreSQL.
 *
 * <pre>{@code
 * @DatabaseTest
 * class ExampleApiTest {
 *     private TestDatabase db;
 *     private TestApp app;
 *     private ApiClient api;
 *
 *     @BeforeEach void start() throws Exception {
 *         db = TestDatabase.create();
 *         db.seedDemoUsers();                  // U1–U5 с ID 1–5
 *         app = TestApp.start(db);
 *         api = app.client();
 *     }
 *
 *     @AfterEach void stop() throws Exception { app.close(); db.close(); }
 *
 *     @Test void example() throws Exception {
 *         api.get("/friends", 1).assertStatus(200);
 *         assertEquals(0, db.count("friendships"));   // проверяем и ответ, и строки в БД
 *     }
 * }
 * }</pre>
 */
package ru.hackathon.friends.support;

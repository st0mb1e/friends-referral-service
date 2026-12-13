/**
 * Стенд запускает HTTP-сервер на свободном порту и создаёт отдельную схему PostgreSQL.
 * Метод close() останавливает сервер, затем тестовая БД удаляет схему.
 *
 * <pre>{@code
 * @DatabaseTest
 * class ExampleApiTest {
 *     @Test void example() throws Exception {
 *         try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
 *             db.seedDemoUsers();
 *             ApiClient api = app.client();
 *             api.get("/health").assertStatus(200);
 *             assertEquals(5, db.count("users"));
 *         }
 *     }
 * }
 * }</pre>
 */
package ru.hackathon.friends.support;

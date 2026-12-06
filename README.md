
Приложение разделено на инфраструктурные и доменные сервисы. Каждый доменный сервис
хранит данные в собственной базе PostgreSQL; статистика использует отдельную БД.

## Сервисы

| Сервис | Модуль | Назначение | База данных |
| --- | --- | --- | --- |
| `discovery-server` | `infra/discovery-server` | Eureka Service Discovery | — |
| `config-server` | `infra/config-server` | Spring Cloud Config Server | — |
| `gateway-server` | `infra/gateway-server` | API Gateway, единая точка входа | — |
| `category-service` | `core/category-service` | Категории событий | `ewm_category` |
| `user-service` | `core/user-service` | Пользователи | `ewm_user` |
| `event-service` | `core/event-service` | События, публичное и приватное API | `ewm_event` |
| `request-service` | `core/request-service` | Заявки на участие в событиях | `ewm_request` |
| `compilation-service` | `core/compilation-service` | Подборки событий | `ewm_compilation` |
| `review-service` | `core/review-service` | Рейтинг и отзывы о событиях | `ewm_review` |
| `stats-server` | `stats/stats-server` | Сервис статистики просмотров | `stats` (контейнер `stats-db`) |

Общие DTO находятся в модуле `core/common-dto`. Все доменные базы `ewm_*` создаются
скриптом `infra/docker/postgres/init.sql` в одном контейнере `ewm-db`; отдельный
контейнер PostgreSQL для каждой доменной БД не требуется.

## Маршрутизация

Маршруты Gateway описаны только в
`infra/config-server/src/main/resources/config-repo/infra/gateway-server.yml`.

| Путь | Сервис |
| --- | --- |
| `/admin/users/**` | `user-service` |
| `/users/*/requests/**` | `request-service` |
| `/users/**` | `event-service` |
| `/admin/categories/**`, `/categories/**` | `category-service` |
| `/admin/compilations/**`, `/compilations/**` | `compilation-service` |
| `/admin/events/**`, `/events/**` | `event-service` |
| `/rating/**` | `review-service` |

Gateway доступен на `http://localhost:8080`. Eureka — `http://localhost:8761`,
Config Server — `http://localhost:8888`.

## Сборка и запуск

Требования: JDK 21, Maven 3.9+ и Docker с Docker Compose.

Из корня проекта соберите JAR-файлы всех модулей:

```bash
mvn clean package -DskipTests
```

Docker-образы сервисов собираются из `target/*.jar`, поэтому сборка нужна до запуска
Compose. Затем поднимите стек:

```bash
docker compose up -d --build
```

Остановить и удалить контейнеры:

```bash
docker compose down
```
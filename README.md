# Courier Tracking

A RESTful Spring Boot application that ingests streaming courier geolocations
(`time`, `courierId`, `lat`, `lng`) and

- logs a **store entrance** when a courier enters the **100 m** radius of a Migros store
  (re-entries to the same store within **1 minute** are not counted),
- tracks the **total distance** each courier has travelled.

Stores are loaded from [`src/main/resources/stores.json`](src/main/resources/stores.json).

## Quick start: one command

Builds the project, runs all tests, starts the application in the background, sends a sample
courier route and prints the result (2 store entrances, ~862 m) and the entrance logs:

```bash
./run.sh            # Linux / macOS / Git Bash
run                 # Windows (cmd or PowerShell: .\run.cmd)
```

| Option | Linux / macOS | Windows |
|---|---|---|
| Skip the tests | `./run.sh --skip-tests` | `run --skip-tests` |
| Stop the application | `./run.sh stop` | `run stop` |
| Use another port | `PORT=9090 ./run.sh` | `run -Port 9090` |

The application keeps running after the script; its logs are in `target/app-<port>.log`
(e.g. `target/app-8080.log`). It runs from its own copy of the jar, so rebuilding does not affect it.

## Requirements

- Java 17+
- Nothing else: the Maven Wrapper (`mvnw`) downloads Maven automatically.

## Run

```bash
# Linux / macOS / Git Bash
./mvnw spring-boot:run

# Windows (cmd / PowerShell)
mvnw.cmd spring-boot:run
```

Or build a jar and run it:

```bash
./mvnw clean package
java -jar target/courier-tracking-1.0.0.jar
```

The app starts on `http://localhost:8080`.
Swagger UI: http://localhost:8080/swagger-ui.html

## Test

```bash
./mvnw test
```

Unit tests cover the distance formula, entrance detection rules (cooldown, staying inside,
independent couriers) and distance accumulation; an integration test exercises the REST API end to end.

To try a running instance by hand:

- `./demo.sh` (Linux / macOS / Git Bash) or `demo` / `.\demo.cmd` (Windows cmd or PowerShell; runs
  `demo.ps1` without changing the execution policy) sends a sample route around Ataşehir MMM Migros
  and prints the entrances and total distance, or
- open [`requests.http`](requests.http) in IntelliJ IDEA / VS Code (REST Client) and run the requests.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/couriers/locations` | Ingest one location |
| `POST` | `/api/couriers/locations/batch` | Ingest a list of locations, processed in order |
| `GET`  | `/api/couriers/{courierId}/total-distance` | Total distance travelled by the courier (404 if never seen) |
| `GET`  | `/api/couriers/{courierId}/store-entrances` | Store entrances of the courier |
| `GET`  | `/api/store-entrances?page=0&size=50` | All store entrances, paginated (`size` ≤ 500) |
| `GET`  | `/api/stores` | Loaded stores |

Location body (`time` is an ISO-8601 instant):

```json
{ "time": "2026-01-01T10:00:00Z", "courierId": "courier-1", "lat": 40.9923307, "lng": 29.1244229 }
```

Example:

```bash
curl -X POST localhost:8080/api/couriers/locations \
     -H "Content-Type: application/json" \
     -d '{"time":"2026-01-01T10:00:00Z","courierId":"courier-1","lat":40.9927807,"lng":29.1244229}'

curl localhost:8080/api/couriers/courier-1/total-distance
# {"courierId":"courier-1","totalDistanceMeters":0.0,"totalDistanceKm":0.0}
```

When a courier enters a store radius the application logs:

```
Courier courier-1 entered store 'Ataşehir MMM Migros' at 2026-01-01T10:00:10Z (50 m from store)
```

## Business rules

- **Entrance** = the courier moves from outside to inside a store's radius (`distance <= 100 m`).
  Further samples while the courier stays inside are not new entrances. A courier's very first
  sample being inside a radius counts as an entrance.
- **Re-entry cooldown**: an entrance to the same store less than 1 minute after the courier's last
  *counted* entrance to that store is ignored. The cooldown is per courier and per store.
- **Overlapping stores**: stores closer than 200 m to each other have overlapping radii; one location
  can enter several stores. Each is a separate entrance, recorded closest store first.
- **Total distance** = sum of the distances between consecutive samples of a courier.
- **Ordering**: samples of the same courier are processed one at a time. A sample older than the
  courier's last processed sample is ignored (`"accepted": false`) so it cannot corrupt distance or
  entrance state. Different couriers are processed in parallel.
- Times are taken from the request's `time` field (event time), not the server clock.

Radius, cooldown and stores file are configurable in
[`application.yml`](src/main/resources/application.yml):

```yaml
courier-tracking:
  stores-file: classpath:stores.json
  store-radius-meters: 100
  reentry-cooldown: 1m
  store-locator: grid   # or linear
  max-stored-entrances: 100000   # most recent entrances kept in memory
```

The batch endpoint accepts at most 1,000 locations per request.

## Design

```
POST /locations ─► CourierController ─► CourierLocationPublisher  (Observer subject, per-courier ordering)
                                           │
                                           ├─► StoreEntranceTracker ─► StoreLocator (grid index) ─► DistanceCalculator
                                           │         └─► StoreEntranceRepository
                                           │
                                           └─► TravelDistanceTracker ─► DistanceCalculator (Haversine)
```

### Design patterns

| Pattern | Where | Why |
|---|---|---|
| **Observer** | `CourierLocationListener` (observer), `CourierLocationPublisher` (subject), `StoreEntranceTracker` and `TravelDistanceTracker` (concrete observers) | Ingestion is decoupled from what is done with a location. A new feature (speed alerts, analytics...) is a new listener bean; the publisher picks it up automatically. |
| **Strategy** | `DistanceCalculator` with `HaversineDistanceCalculator` | The distance algorithm can be swapped (e.g. Vincenty for more accuracy) without changing the trackers. |
| **Strategy** | `StoreLocator` with `GridStoreLocator` (default) and `LinearStoreLocator` | How nearby stores are found is selectable by config (`store-locator: grid / linear`). |
| **Repository** | `StoreRepository`, `StoreEntranceRepository` | Storage is hidden behind a small interface; the in-memory implementation can be replaced with a database. |
| **Singleton / Dependency Injection** | Spring-managed beans | One shared, thread-safe instance of each service. |

### Performance and scalability

**Many stores: spatial grid index.** Instead of measuring the distance to every store for every
location, `GridStoreLocator` divides the map into cells at least 100 m wide. A store within 100 m of
a courier can only be in the courier's cell or one of the 8 neighbouring cells, so each location is
checked against a handful of stores regardless of how many stores exist. A test verifies that the
grid returns exactly the same stores as a brute-force scan (2,000 stores in Istanbul, and at a high
latitude where longitude degrees are much shorter).

Rough lookup cost per location on a laptop (random points over Istanbul):

| Stores | Linear scan | Grid index |
|---:|---:|---:|
| 5 | ~0.8 µs | ~0.1 µs |
| 100 | ~15 µs | ~0.15 µs |
| 1,000 | ~145 µs | ~0.2 µs |
| 10,000 | ~1,400 µs | ~1 µs |

**Bounded memory.** The entrance tracker keeps state only for a courier's *active* stores (inside,
or entered less than the cooldown ago) and drops the rest, so it holds a few entries per courier
regardless of the number of stores, and nothing for couriers that are away from stores. Total
distances are business data and are kept per courier. Entrances are indexed by courier so per-courier
queries do not scan everything, the list of all entrances is paginated, and only the most recent
`max-stored-entrances` entrances are kept in memory (otherwise sustained load would eventually exhaust
the heap; the full history belongs in a database).

**Where the time goes.** Without HTTP, the business logic (publisher + grid + both trackers, 10,000
stores) processes **~2-3 million locations per second** on 8 threads, a few microseconds each. Over
HTTP a single location per request reaches ~7,000/s, so >99% of the cost is HTTP and JSON, not the
tracking logic. The biggest lever is therefore sending several locations per request: use
`POST /api/couriers/locations/batch` (a courier app can buffer 10-50 pings).

#### Load test results

Each scenario ran against a fresh instance on a laptop (8 cores, the load generator on the same
machine). Couriers random-walk near stores (20-80 m steps every 10 s, 50 locations each) and send
their locations in order; many couriers send in parallel. After each run, every courier's total
distance and list of entrances fetched from the API were compared with a single-threaded reference
computed with the brute-force locator.

| Stores | Couriers | Parallel | Locations / request | Locations | Throughput | p50 / p99 latency | Result |
|---:|---:|---:|---:|---:|---:|---:|---|
| 5 | 1,000 | 64 | 1 | 50,000 | ~7,200/s | 4 / 54 ms | identical to reference |
| 1,000 | 1,000 | 64 | 1 | 50,000 | ~7,300/s | 5 / 52 ms | identical to reference |
| 10,000 | 1,000 | 64 | 1 | 50,000 | ~6,700/s | 5 / 53 ms | identical to reference |
| 10,000 | 2,000 | 200 | 1 | 100,000 | ~9,200/s | 11 / 120 ms | identical to reference |
| 10,000 | 1,000 | 64 | 50 | 50,000 | ~40,000/s | 68 / 223 ms (per batch) | identical to reference |
| 10,000 | 5,000 | 64 | 10 | 250,000 | ~31,000/s | 11 / 105 ms (per batch) | identical to reference |

- Throughput does not depend on the number of stores (grid index).
- Batching gives 2-5x more throughput.
- With `max-stored-entrances=1000` the server kept exactly 1,000 entrances under the same load.
- Server memory stayed at ~260-390 MB (JVM working set) in all scenarios.
- The load test found one real issue, now fixed: when a location entered two overlapping stores at
  once, the order of the two entrances depended on hash order. They are now recorded closest first.
- Logging every entrance at INFO had no measurable impact, so logging is kept synchronous.

**Concurrency.** Tomcat already serves requests on a thread pool, so no extra threads are created.
Shared state uses concurrent collections, and a per-courier lock keeps each courier's samples in
order while different couriers are processed in parallel.

### Notes and limitations

- Data is kept **in memory** and is lost on restart; only the most recent entrances are kept.
  For production, entrances and distances would move to a database.
- Running several instances would split a courier's state across instances. The usual fix is to
  ingest from a message broker partitioned by courier id (e.g. Kafka), which keeps a courier on one
  consumer and preserves order, with state in a database / Redis.
- Distances use the Haversine formula on a spherical earth (error ≲ 0.5%). GPS jitter is not
  filtered, so a standing courier may accumulate a little distance.
- The grid does not handle the ±180° meridian, irrelevant for stores in Turkey.

## Project structure

```
src/main/java/com/migros/couriertracking
├── config/       CourierTrackingProperties (radius, cooldown, stores file)
├── domain/       Store, CourierLocation, StoreEntrance, GeoPoint
├── event/        Observer: CourierLocationListener, CourierLocationPublisher
├── geo/          Strategy: DistanceCalculator (Haversine), StoreLocator (grid / linear)
├── repository/   StoreRepository (stores.json), StoreEntranceRepository
├── tracking/     StoreEntranceTracker, TravelDistanceTracker
└── web/          REST controllers, DTOs, exception handler
```

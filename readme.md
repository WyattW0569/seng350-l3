# SENG 350 - PTS Need 1: Distributed Broker & Observer Implementation

## Project Structure
- `Callback.ice` — Shared ZeroC Ice Slice contract (`BusMsg`, `Broker`, `OCCManager`, `BusObserver`, `OperatorView`)
- `broker/` — Central Broker Service Locator & dynamic client/server registry (port `9000`)
- `server/` — OCC Central Ingestion Server (`./storage/<busId>/` archiving & notification routing, port `8000`)
- `client/` — Automated Multi-Bus Simulator Harness, `BusObserverImp`, metrics calculator & CSV exporter
- `benchmarks/` — Raw latency CSVs and aggregated `benchmark_summary.csv`

## Prerequisites
- Java JDK 11+
- ZeroC Ice 3.7.9 (`slice2java` available on PATH)
- Linux / macOS / Windows (uses included Gradle Wrapper)

## Build
```sh
chmod +x gradlew
./gradlew clean build
```
This compiles `Callback.ice` and builds `broker.jar`, `server.jar`, and `client.jar`.

## Execution
Run all commands from the project root directory in **3 separate terminals**:

1. **Start the Central Broker (Terminal 1):**
   ```sh
   java -jar broker/build/libs/broker.jar
   ```

2. **Start the OCC Central Ingestion Server (Terminal 2):**
   ```sh
   java -jar server/build/libs/server.jar
   ```
   *(Server automatically registers with the Broker on startup and unregisters cleanly on `Ctrl+C`.)*

3. **Run the Bus Simulator / Benchmark Harness (Terminal 3):**
   ```sh
   java -jar client/build/libs/client.jar <numBuses> <msgsPerBus> <frequencyMs> <generalInterest%> <critical%> [risk%]
   ```

   **Example Concurrency Sweeps (10, 50, 100 Simulated Buses):**
   ```sh
   java -jar client/build/libs/client.jar 10 20 100 10 20 20
   java -jar client/build/libs/client.jar 50 20 100 10 20 20
   java -jar client/build/libs/client.jar 100 20 100 10 20 20
   ```

## Output
- **Archived Images**: `./storage/<busId>/<tag>-YYYY-MM-DD-HH-mm-ss_<seq>.jpg`
- **Benchmark CSVs**: `./benchmarks/benchmark_summary.csv` and `./benchmarks/raw_latencies_*.csv`
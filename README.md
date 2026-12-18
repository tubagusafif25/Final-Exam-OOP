# liveQuiz

A live classroom quiz game for a local network. One laptop runs the **server**. The teacher opens the
**app** and hosts a quiz on the projector, and students join from their own laptops with a 4-digit PIN.
Everyone sees the questions at the same moment, answers against the clock, and the scoreboard updates
after every question.

EF234302 Object-Oriented Programming final exam. Tubagus Muhamad Afif, 5025251083.

| | |
|---|---|
| Language | Java 17 (Swing + FlatLaf, bundled Inter font) |
| Network | TCP sockets, newline-delimited JSON, port 5555; LAN discovery on UDP port 4446 |
| Storage | SQLite (`data/livequiz.db`, created on first run with two sample quizzes) |
| Libraries | all in `lib/`; nothing to download |

## Features

- **Host:** quiz library, an in-app quiz editor with live validation, a lobby with a big PIN, live
  answer counts, answer charts, an animated scoreboard and podium, game history and CSV export.
- **Player:** join with a PIN and nickname, answer with the mouse or keys 1–4, see right or wrong
  straight away, your rank and who you are chasing.
- **Lobby chat and emoji reactions.**
- **Survives bad networks:**
  - heartbeat every 5 s;
  - a silent connection is dropped after 15 s;
  - the app reconnects on its own (1, 2, 4, 8 … s) and puts you back in the same game with your score;
  - if the host drops, the game pauses (timer frozen) for up to 60 s.
- **Accessible:** every answer has a colour *and* a shape, text contrast passes WCAG AA (checked by
  tests), click targets are 44 px or larger, everything works from the keyboard, and `--reduced-motion`
  turns animations off.

## Requirements

- **JDK 17 or newer** (a JDK, not only a JRE, because the scripts compile the source). Check it with:

```bash
javac -version
```

- Windows, macOS or Linux. All laptops must be on the same network (or use one laptop for everything).

## Install and run

1. Download or clone this repository.
2. Build it once. On Windows, double-click `build.bat`. On macOS or Linux, run:

```bash
./build.sh
```

3. **Start the server** on one laptop: `server.bat` on Windows (it also opens a small monitor window).
   On macOS or Linux, run the command below. It prints the addresses other laptops can use.

```bash
./server.sh --console
```

4. **Start the app** on every laptop: `client.bat` on Windows. On macOS or Linux, run:

```bash
./client.sh
```

   The app finds a server on the LAN by itself. If it doesn't, click **Change** next to the server
   name and type the server's address (for example `192.168.1.10`, port `5555`).
5. **Teacher:** click **Host a game**, pick a quiz, click **Host**. A PIN appears.
6. **Students:** type the PIN and a nickname, then click **Join game**.
7. **Teacher:** click **Start** once players are in, then press **Space** to move on after each question.

Useful options:

| | |
|---|---|
| server | `--port 5556  --db path/to/file.db  --name "Room 101"  --console` |
| app | `--host 192.168.1.10  --port 5555  --reduced-motion` |

## Tests

Run `test.bat`, or on macOS or Linux run:

```bash
./test.sh
```

127 automated JUnit 6 tests in `test/livequiz/` (results are written to `evidence/junit/`):

| Kind | Classes | What they cover |
|---|---|---|
| Unit | `JsonTest`, `MessageTest`, `QuizValidationTest`, `ScoringTest` | protocol parsing, boundary values, equivalence partitions |
| Unit with stubs | `GameRoomTest` | `FakeScheduler`, `FakePeer` and `RecordingRecorder` stand in for the clock, network and database |
| Multithreaded | `RoomManagerConcurrencyTest` | 60 simultaneous joins, name races, simultaneous answers, unique PINs |
| Integration | `NetworkIntegrationTest` | real server and sockets: full game, bad input, client crash, 15 s timeout, server down and back, reconnect mid-game, 30 concurrent clients |
| Database | `DatabaseTest` | SQLite on a temp file: CRUD, history, CSV escaping, persistence |
| Accessibility | `ThemeContrastTest` | WCAG 2.2 AA contrast of every colour pair |

**Distributed load test:** the server runs in one process and a swarm of bot clients in other processes
or on other laptops. To let a bot host a quiz by itself, run `bots.bat --auto 1 --bots 50`. To have bots
join a game you are hosting, run `bots.bat --pin 1234 --bots 30`. On macOS or Linux, use `./bots.sh`
with the same options. Result from the last 50-bot run (`evidence/botswarm-50.txt`): 50/50 bots
finished, 400/400 answers acknowledged, 0 errors, question delivery p95 9 ms.

## Troubleshooting

| Problem | What to do |
|---|---|
| `javac not found` | Install a JDK 17+ (e.g. Temurin) and reopen the terminal. |
| "Port 5555 is already in use" | Another server is running. Close it or start with `--port 5556` (and use that port in the app). |
| The app can't find the server | Type the server's address yourself (**Change**). Both laptops must be on the same Wi-Fi; campus Wi-Fi often blocks laptop-to-laptop traffic, so a phone hotspot works better. |
| Windows Firewall prompt on the server | Allow Java on **Private networks**. Otherwise others can't connect. |
| "Reconnecting…" banner | The network or server dropped. The app retries for about 30 s, then offers **Try again**. Your score is kept if the game is still running. |
| "Could not get back into the game" | The server was restarted, so that game is gone. Join the new game with its PIN. |
| Text looks blurry on Windows | Right-click `javaw.exe` → Properties → Compatibility → High DPI → "Application". |
| Start over with an empty database | Stop the server and delete `data/livequiz.db`. The two samples come back on the next start. |

## Project layout

```
src/livequiz/common    protocol: Message, Json, LineChannel, Quiz, Question
src/livequiz/server    LiveQuizServer, ClientHandler, RoomManager, GameRoom (state machine), Scoring
src/livequiz/db        SQLite DAOs
src/livequiz/client    App, screens/ (Home, Library, Editor, History, HostRoom, PlayerRoom), ui/, net/
src/livequiz/tools     BotSwarm load tester
test/livequiz          JUnit tests; dev/ holds the GUI screenshot tours
evidence/              test reports, load test output, screenshots
```

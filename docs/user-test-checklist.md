# liveQuiz: manual test checklist

Fill this in while you test. The report uses only what is written here, so mark what really happened.
Result: ✓ pass, ✗ fail (write what went wrong), – not tried.

Tester: ____________  Date: ________  Laptops used: ___  OS: ___________  Network: ___________

## A. Setup

| # | Step | Expected | Result | Notes |
|---|---|---|---|---|
| A1 | Run `build.bat` | "Build OK." | | |
| A2 | Run `server.bat` | Server window opens and the console shows the LAN address | | |
| A3 | Run `client.bat` on a second laptop | App finds the server by itself, or via **Change** | | |

## B. Hosting and playing

| # | Step | Expected | Result | Notes |
|---|---|---|---|---|
| B1 | Host → create a new quiz in the editor, then save | Saved; shows in the library | | |
| B2 | Try to save a question with an empty answer | ⚠ mark and a clear message; save blocked | | |
| B3 | Host the quiz | Lobby shows the PIN | | |
| B4 | Join from another app with a wrong PIN | Clear error at the PIN field | | |
| B5 | Join with the right PIN | Name appears in the host lobby | | |
| B6 | Join with the same nickname again | "already called …" error | | |
| B7 | Chat and send reactions in the lobby | Appear on both screens | | |
| B8 | Start; answer with the mouse and with keys 1–4 | "Locked in", then Correct / Not this time | | |
| B9 | Play to the end | Scoreboard each round, podium at the end | | |
| B10 | Game history → Export CSV | File opens in Excel with names and points | | |

## C. Failures (the exam asks for these)

| # | Step | Expected | Result | Notes |
|---|---|---|---|---|
| C1 | During a question, turn off a **player's** Wi-Fi for ~5 s, then turn it back on | Host sees them go offline; player comes back with their score | | |
| C2 | Close the **host's** app during a question | Players see "Paused"; timer frozen | | |
| C3 | Reopen the host app within 60 s, then join the same game | Game resumes where it was | | |
| C4 | Close the **server** window | Apps show "Reconnecting…", then "not responding" with **Try again** | | |
| C5 | Start the server again, then click **Try again** | Back to home with "Could not get back into the game" | | |
| C6 | Start the app while no server is running | Friendly error, no freeze or crash | | |

## D. Timing (optional, for the usability section)

Ask 3–5 classmates to do these without help. Write each person's time in seconds and whether they
managed it.

| Task | P1 | P2 | P3 | P4 | P5 |
|---|---|---|---|---|---|
| Join a game from the home screen | | | | | |
| Answer a question | | | | | |
| (host) Create a 2-question quiz | | | | | |

## E. SUS questionnaire (optional; 1 = strongly disagree, 5 = strongly agree)

1. I think that I would like to use this system frequently.
2. I found the system unnecessarily complex.
3. I thought the system was easy to use.
4. I think that I would need the support of a technical person to be able to use this system.
5. I found the various functions in this system were well integrated.
6. I thought there was too much inconsistency in this system.
7. I would imagine that most people would learn to use this system very quickly.
8. I found the system very cumbersome to use.
9. I felt very confident using the system.
10. I needed to learn a lot of things before I could get going with this system.

| Person | Q1 | Q2 | Q3 | Q4 | Q5 | Q6 | Q7 | Q8 | Q9 | Q10 |
|---|---|---|---|---|---|---|---|---|---|---|
| P1 | | | | | | | | | | |
| P2 | | | | | | | | | | |
| P3 | | | | | | | | | | |

Score per person = ((sum of Q1, Q3, Q5, Q7, Q9 − 5) + (25 − sum of Q2, Q4, Q6, Q8, Q10)) × 2.5

# Lifestyle Agent

An Android app with one conversational agent for nutrition and fitness. It knows what you ate and burned today, learns your habits over time, and rearranges the rest of your day when plans change.

**Status:** early version running on a real phone. The agent itself is not built yet.

Works today:
- Estimates calories burned from Health Connect (steps, workouts) plus resting burn
- Logs meals and shows what is left to eat for a daily deficit goal
- Keeps a day history and corrects it when the watch syncs late
- Reads weight and body composition from openScale on the same phone, and uses the weight in the burn estimate
- Imports body circumferences from a file shared by the measuring app
- Shows actual sleep, with time awake removed (optional permission)

## Design principles
- The agent talks and decides; plain code does the arithmetic and enforces safety limits.
- Data stays on the phone. A cloud model receives only what an answer needs, after consent.
- Estimates are labelled as estimates.
- Agent quality is measured with evals on synthetic users.

## Stack
Kotlin, Jetpack Compose, Health Connect.

## Documents
- [Specification (Hebrew)](docs/spec.md)
- [Clickable mockup](docs/mockup/index.html), sample data only

Not medical advice.

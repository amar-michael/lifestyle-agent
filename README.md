# Lifestyle Agent

An Android app with one conversational agent for nutrition and fitness. It knows what you ate and burned today, learns your habits over time, and rearranges the rest of your day when plans change.

**Status:** planning done, feasibility check in progress. There is no working app yet.

## Design principles
- The agent talks and decides; plain code does the arithmetic and enforces safety limits.
- Data stays on the phone. A cloud model receives only what an answer needs, after consent.
- Estimates are labelled as estimates.
- Agent quality is measured with evals on synthetic users.

## Planned stack
Kotlin, Jetpack Compose, Health Connect.

## Documents
- [Specification (Hebrew)](docs/spec.md)
- [Clickable mockup](docs/mockup/index.html), sample data only

Not medical advice.

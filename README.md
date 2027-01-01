# Lifestyle Agent

An Android app with one conversational agent for nutrition and fitness. It knows what you ate and burned today, learns your habits over time, and rearranges the rest of your day when plans change.

**Status:** early version running on a real phone. The agent itself is not built yet.

Works today:
- Estimates calories burned from Health Connect (steps, workouts) plus resting burn
- Shows calories eaten against the burn expected by midnight in one ring, with protein, carbs and fat inside it; the forecast follows the waking time and usual movement
- Logs meals against a goal: keep weight, a deficit or a surplus, with optional macro targets in grams
- Plans six meal times, three hours apart, from the waking time, and sizes the next meal by what is left
- Draws a turning hologram of the body from sex, height and the latest circumferences, in plain Compose with no 3D library; turning it by finger shows each measurement in place
- Saves products by their label and builds a meal from them, including cooked against dry weight
- Turns a free Hebrew sentence or a label photo into foods and amounts with a model (optional, your own free Groq key); the numbers come from saved labels, then from the national nutrition table (local search, the model only picks a row), and only then from a marked estimate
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
Kotlin, Jetpack Compose, Health Connect, Groq API (structured outputs, vision).

## Documents
- [Specification (Hebrew)](docs/spec.md)
- [Clickable mockup](docs/mockup/index.html), sample data only

Food values in `app/src/main/assets/foods.tsv`: Israel's national nutrition database, Ministry of Health, via [data.gov.il](https://data.gov.il/dataset/nutrition-database). Rebuild with `tools/build_food_table.py`.

Not medical advice.

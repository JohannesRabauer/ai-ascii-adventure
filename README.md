# AI ASCII Adventure

A fantasy text adventure told by a language model that runs on your own machine.
Java, Spring Boot, Vaadin, LangChain4j and Ollama. No cloud, no API key, no database.

Every adventure has three acts and twelve turns, one companion with a voice of their own,
visible dice rolls and a guaranteed ending. Finished adventures are kept in a chronicle.

## How it works

The rules live in Java. The model only narrates.

1. You pick one of four actions. Each shows its kind, its risk and its chance of success.
2. The engine rolls a d20 and decides success or failure.
3. One request goes to the model. It answers with one JSON document in a fixed schema:
   the picture to show, the narration, proposed effects, the companion's line and the next choices.
4. The engine checks every proposal against the rules before anything changes:
   health may only move inside the range the dice allow, items must exist to be lost,
   choices are cleaned up. Then the game is saved.

A story director tells the model what each scene has to achieve, so the plot escalates
and ends: turn 12 is the final confrontation, and it is fought until someone falls.

### The ASCII art

The model never draws. It chooses from a library of prepared pictures by tag, and the
scene composer layers them: a 64x16 background, one figure standing on its ground line,
and an optional weather effect.

The library is the folder `src/main/resources/art`:

| Folder | Size limit | What it is |
| --- | --- | --- |
| `backgrounds` | exactly 16 lines, 64 columns | places; keep columns 17-47 of lines 5-15 empty for the figure |
| `creatures` | 30 columns, 11 lines | creatures and objects |
| `companions` | 16 columns, 7 lines | portraits of the sidekicks |
| `items` | 8 columns, 3 lines | one icon per item type |

The file name is the tag. Drop a new `swamp_hut.txt` into `backgrounds` and the narrator
can use it from the next start: the tags are handed to the model as the only allowed values.

### The optional art pack

The built-in library is small and hand-made. For everything else the narrator also names the
creature in its own words ("scorpion", "black cat"), and the game looks that name up in a local
art pack: about 1,600 hand-drawn pieces for some 700 subjects, taken from
[The ASCII Art Emporium (labelled)](https://huggingface.co/datasets/Csplk/The.ASCII.Art.Emporium.labelled).
A built-in picture always wins when the library has one.

The pack is not part of this repository. The drawings belong to their artists and are shared as
CC BY-NC-SA 4.0, so they are for playing on your own machine; the artists' initials stay in the art.
To build it, download the two `pieces/*.parquet` files of the dataset into a folder and run:

```
pip install pyarrow
python tools/build_art_pack.py <that folder>
```

This writes `art-pack/pack.json`. Without that file the game simply uses its own library.

## Run it

You need Docker and an NVIDIA graphics card with about 4 GB of free memory.

One command builds the game, starts it together with its own Ollama, and downloads the model
(about 3.3 GB) on the first start:

```
docker compose -f Docker/docker-compose.yml up
```

Then open http://127.0.0.1:8080. The very first scene can take a few minutes while the model loads.
Saved games are written to `saves/` in the project folder.

### For development

With Java 17 or newer you can run the game from source and keep only Ollama in Docker:

```
docker compose -f Docker/docker-compose.yml up -d ollama
./mvnw spring-boot:run
```

The game's Ollama listens on port **11435**, so it does not collide with an Ollama you may
already run on 11434. To use your own Ollama instead, change `ollama.base-url` in
`src/main/resources/application.properties`.

### Another model

Set `ollama.model-name` in `application.properties` and start the container with the same name:

```
ADVENTURE_MODEL=qwen3:4b docker compose -f Docker/docker-compose.yml up -d
```

Any model that Ollama can constrain to a JSON schema works. For models that think by default,
set `ollama.think=false`.

### If the narrator is slow

The first answer after a start has to load the model. If every answer is slow, the model is
probably running on the CPU because the graphics card was full when it loaded. Check with
`docker exec ollama-ascii-adventure ollama ps` (the PROCESSOR column should say GPU), free
some graphics memory and run `docker restart ollama-ascii-adventure`.

## Saves

Every adventure is one JSON file in the folder `saves`. Delete a file to delete the adventure.

## Tests

```
./mvnw test
```

To let the engine play a whole adventure against the real model, without the web interface:

```
./mvnw test -Dtest=PlaythroughIT -Dplaythrough=true
```

## YouTube

The first version of this project was built in
[live coding sessions on YouTube](https://youtube.com/live/2P7NASv-LdE).

## Trello

The development board is
on [Trello](https://trello.com/invite/b/68a21e5e5276ae326e17a463/ATTI4a0821405f00cdf3016489629e91b9b62AC891B8/java-local-ai-rpg-game).

# SayBlock

A client-side Fabric mod for Minecraft 26.4. Your microphone is always listening, and whenever you say a block's name in a sentence, every block of that type in a big column around you is deleted, all the way down to bedrock. Say "do you have a stone pickaxe?" and the stone is gone.

- Speech recognition runs locally with [whisper.cpp](https://github.com/ggerganov/whisper.cpp) (via whisper-jni). Nothing is sent online.
- Clearing uses vanilla `/fill`, so the server needs no mods. You just need to be OP (works on Aternos).
- Press **K** in game for settings: microphone, sensitivity, radius, cooldown, speech model.

**Download:** https://modrinth.com/mod/say-block

Found a bug or want a feature? [Open an issue](../../issues).

## Building

Needs JDK 25+.

```bash
./gradlew build
```

The mod jar ends up in `build/libs/`. `./gradlew runClientGameTest` runs the in-game end-to-end test.

## License

MIT

# SayBlock

**Say a block's name out loud and it's gone.** Every block you name disappears in a 51×51 column around you, from the sky all the way down through bedrock.

You don't have to say the block on its own. SayBlock listens all the time and picks block names out of normal talk:

> "Oh wait, do you have a **stone** pickaxe? I'd like to mine some **deepslate** here to make a **furnace**."

→ stone, deepslate **and** furnace are deleted. Say it by accident and it still counts. That's the point: talk to your friends, try not to say "dirt", and watch the world vanish under you.

{GALLERY}

## How it works

1. **Your mic, your PC.** SayBlock records from your microphone and runs **Whisper** (OpenAI's open speech-recognition model, via whisper.cpp) **on your own computer**. Nothing goes to the internet, and there's no account or API key.
2. **Block finder.** Every block in the game counts, including modded ones. It handles how people actually say things:
   - `deep slate` → deepslate, `nether rack` → netherrack, `red stone` → redstone
   - plurals: `logs`, `torches`, `leaves`
   - the longest name wins: `stone bricks` deletes stone bricks, `stone pickaxe` deletes stone
   - group words clear the whole group: `log`, `wood`, `leaves`, `ore`, `door`, `wool`, `bed`, `planks`, `flower`, `wall`…
   - materials clear the ore and the block: `diamond` → diamond ore + deepslate diamond ore + block of diamond
   - `torch`, `sign`, `banner` also clear the wall versions
3. **Clearing.** SayBlock sends vanilla `/fill … air replace <block>` commands, split into slabs that start at your feet and work outward. **The server doesn't need any mod**: Aternos, vanilla, Paper, Fabric or singleplayer all work. You just need **OP**, or cheats on in singleplayer.
4. **No chat spam.** The "Successfully filled X blocks" messages are hidden, for you and for other ops who also have the mod.

## Install (Windows)

**Easiest:** use the **Modrinth App** (or Prism Launcher). Make a **Fabric 26.4** profile, search **SayBlock**, press Install. Fabric API comes with it automatically.

**Official Minecraft Launcher:**
1. Install **Fabric Loader for 26.4** with the installer from [fabricmc.net/use](https://fabricmc.net/use/installer/).
2. Put **SayBlock** and **[Fabric API](https://modrinth.com/mod/fabric-api)** into `%APPDATA%\.minecraft\mods`.
3. Start the **fabric-loader-26.4** profile.

**First time in game:** press **K**, then **Download** to get the speech model (142 MB, one time only). Then start talking.

> **"Speech engine didn't load"?** Install the [Microsoft Visual C++ Redistributable (x64)](https://aka.ms/vs/17/release/vc_redist.x64.exe) and restart Minecraft. Most gaming PCs already have it.
> **Mic not working?** In Windows Settings → Privacy & security → Microphone, turn on "Let desktop apps access your microphone". Then pick your mic in the K menu.

## Playing with friends (e.g. on Aternos)

- **Everyone** who wants their voice to count installs SayBlock. Each player's mod only listens to **their own** mic.
- On the server, **OP everyone** (`/op name`, or the Aternos *Players → Operators* page). Without OP, the mod tells you it can't clear anything.
- The server itself stays plain. Keep it on 26.4 so it matches the mod.
- Tip: wear headphones, or your mic will pick up your friends' voices from your speakers.

## The K menu

| Setting | What it does |
|---|---|
| Listening | Turn the mod on/off |
| Microphone | Choose which mic to use |
| Mic sensitivity | Higher catches quieter speech (and more background noise) |
| Radius | 25 = 51×51 (default). From 5×5 up to 81×81 |
| Cooldown | Seconds before the same block can trigger again (default 2) |
| Speech | **Fast** (75 MB), **Balanced** (142 MB, default), **Accurate** (466 MB). Slower PCs: use Fast |
| Show what it heard in chat | Prints every sentence it understood, for debugging |

The top-left of your screen shows whether it's listening, a mic level bar, what it heard, and what it cleared.

## Good to know

- **English only.** Speech is processed after you finish a sentence. A short pause sends it; usually that takes 0.2–1.5 s depending on your PC.
- **Java Edition only.** Bedrock players can't use mods.
- **Windows x64** is the main target. macOS (Apple Silicon) also works. Linux is untested.
- It changes the world for real, so don't use it on a world you care about.
- Only the model files are downloaded, from Hugging Face (`ggerganov/whisper.cpp`), and only when you press Download.

## Credits

Speech recognition: [whisper.cpp](https://github.com/ggerganov/whisper.cpp) (MIT) via [whisper-jni](https://github.com/GiviMAD/whisper-jni) (Apache-2.0), with OpenAI's Whisper models (MIT).

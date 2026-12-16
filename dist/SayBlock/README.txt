SayBlock  -  say a block, it disappears
=========================================
Minecraft Java 26.4 (Fabric). Windows.

Say any block name out loud, even in the middle of a normal sentence, and that
block is deleted in a 51x51 column around you, all the way down to bedrock.
"do you have a stone pickaxe? I want to mine deepslate for a furnace"
  -> stone, deepslate and furnace are gone.


INSTALL (2 minutes)
-------------------
1. Open the Minecraft Launcher once and start the game once (if you never have).
   Then close the launcher.
2. Double-click  "Install SayBlock.bat"  in this folder.
   - It adds Fabric for 26.4, copies the mods into their own folder
     (%APPDATA%\.minecraft\sayblock), and creates a "SayBlock" profile.
   - Say Y to download the speech model (142 MB, one time).
   - If it says the Visual C++ runtime is missing, say Y (Microsoft's installer).
   Windows may warn that the file is from the internet: click "More info" -> "Run anyway".
3. Open the Minecraft Launcher, choose the "SayBlock" profile next to Play, press Play.

Your normal Minecraft, worlds and other mods are not touched.

Using the Modrinth App or Prism instead? Just make a Fabric 26.4 profile and add
"SayBlock" from Modrinth. You don't need this folder.


PLAYING
-------
- Join the server (it's in your list if it was in your normal one).
- You must be OP on the server, or nothing gets cleared.
  Aternos: Players -> Operators -> add everyone. Or the owner types /op yourname.
- Press K for the menu: on/off, microphone, sensitivity, radius, cooldown, speech model.
- Top-left of the screen shows: listening / hearing you / what it heard / what it cleared.
- Wear headphones, or your mic hears your friends from your speakers.


PROBLEMS
--------
"No microphone found" / level bar never moves:
    Windows Settings -> Privacy & security -> Microphone ->
    turn on "Let desktop apps access your microphone". Pick your mic in the K menu.
"Speech engine didn't load":
    Install https://aka.ms/vs/17/release/vc_redist.x64.exe and restart Minecraft.
"Not OP here":
    Ask the server owner to /op you.
Slow to react on an older PC:
    K menu -> Speech: Fast.


UNINSTALL
---------
Delete the folder %APPDATA%\.minecraft\sayblock and delete the "SayBlock"
profile in the launcher (Installations tab).

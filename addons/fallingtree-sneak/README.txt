JewCraft version of Falling Tree (server only)

What it is
  Falling Tree 1.21.1.11 (https://github.com/Rakambda/FallingTree, LGPL-3.0) with a small patch.
  jewcraft-sneak-toggle.patch is the whole change; it applies to the unmodified 1.21.1.11 release.
  The patched mod is meant for the server only. Players keep the normal Falling Tree in their pack.

What it adds (all per player, saved as tags on the player, like the existing /fallingtree toggle)
  /fallingtree sneak   Swaps what Shift does: "Shift = one log, normal chop = whole tree" and the opposite.
                       Players who never use it get whatever the server's sneakMode says (now SNEAK_DISABLE).
  /fallingtree status  Says whether Falling Tree is on for the player and what Shift does.
  /fallingtree toggle  Already in the stock mod: turns tree felling off or on for that player.

How it is built
  GitHub builds it, not the server PC (the PC does not have the memory to spare while the server runs).
  .github/workflows/build-fallingtree.yml runs on every push that touches this folder, or by hand from the
  Actions tab ("Build FallingTree (JewCraft)", Run workflow). The jar is the artifact of the run:
  FallingTree-1.21.1-1.21.1.11-jewcraft.jar. It is deliberately not a Release (the update watcher reads releases).

Using it
  1. Download the artifact, unzip it, and copy the jar into server-extra-mods\ (jars there are not in git).
  2. Add the stock jar's name (FallingTree-1.21.1-1.21.1.11.jar) to scripts\blocked-server-mods.txt so the
     update script leaves it out of the server.
  3. Run the update as usual.

When Falling Tree itself is updated
  Check whether the patch still applies (git apply --check) and build again against the new tag. If it does not
  apply, the patch is only about 100 lines and the three touch points are easy to find: SneakMode.flipped(),
  FallingTreeCommon.getSneakModeFor(), and the command registration in the NeoForge ServerCommandRegistrationListener.

R. Kelly Mode (settings screen, added 5 Dec 2026)
  A client part of the same jar: an "R. Kelly Mode..." button beside the Done button of the Options screen opens a screen with two
  switches (felling on or off, felling while standing or while sneaking). They run /fallingtree toggle and /fallingtree sneak,
  and the server sends the player their current state (optional message "fallingtree:jewcraft-state") on join and after each change.
  This one needs the same jar on the players' side: put the jewcraft jar into the Modrinth instance instead of the stock Falling Tree.
  Players without it keep the chat commands. Keep the jar name the same on the server and in the pack.

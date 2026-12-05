package jewcraft.greetings;

/** The settings file written on the very first start (when config/jewcraftgreetings.json does not exist yet). */
final class Defaults {
    private Defaults() {}

    static final String JSON = """
{
  // JewCraft Greetings settings. The full guide is addons/jewcraft-greetings/README.md in the pack repo.
  // If the file named in followFile exists, the mod uses that file instead of this one.
  "followFile": "C:/MinecraftServers/jewcraft-pack/server-overrides/config/jewcraftgreetings.json",
  "location": { "name": "Orlando", "latitude": 28.5384, "longitude": -81.3789, "timeZone": "America/New_York" },
  "greetings": [
    {
      "id": "hanukkah",
      "name": "Hanukkah",
      "hebrewDate": "25 Kislev",
      "nights": 8,
      "startsAt": "sunset",
      "once": "perNight",
      "delaySeconds": 3,
      "show": [
        { "type": "title",
          "title": "<gradient:#FFD54A:#FFFFFF:#4FA3FF><bold>Happy Hanukkah JewCraft!</bold></gradient>",
          "subtitle": "<#BFE3FF>Happy {nightWord} night of Hanukkah!</#BFE3FF>",
          "fadeIn": 1, "stay": 5, "fadeOut": 1.5 },
        { "type": "chat",
          "text": "<gold>\\u2721</gold> <gradient:#FFD54A:#4FA3FF><bold>Happy Hanukkah JewCraft!</bold></gradient> <gold>\\u2721</gold><newline><aqua>Happy {nightWord} night of Hanukkah, {player}!</aqua> <yellow>Here are 3 Gelt for you.</yellow>" },
        { "type": "sound", "sound": "minecraft:ui.toast.challenge_complete", "volume": 0.7 },
        { "type": "particles", "shape": "menorah", "lit": "{night}", "seconds": 8, "distance": 2.5 },
        { "type": "firework", "delay": 1, "count": 2, "spacing": 0.6, "shape": "large_ball",
          "colors": ["#4FA3FF", "#FFFFFF", "#FFD54A"], "fadeColors": ["#FFFFFF"], "twinkle": true, "trail": true, "rise": 1.2 },
        { "type": "give", "item": "shalomcraft:gelt", "count": 3 }
      ]
    }
  ]
}
""";
}

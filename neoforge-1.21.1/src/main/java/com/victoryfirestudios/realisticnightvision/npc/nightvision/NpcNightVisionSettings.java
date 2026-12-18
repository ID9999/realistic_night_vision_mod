package com.victoryfirestudios.realisticnightvision.npc.nightvision;

/**
 * Extra per-NPC settings, added to Custom NPCs' AI data ({@code DataAI}) by {@code DataAIMixin}. Saved with the NPC
 * and sent with the AI tab, so the GUI edits them like the tab's own settings.
 */
public interface NpcNightVisionSettings {
    int DEFAULT_DARK_RANGE = 8;
    int MAX_RANGE = 128;

    boolean npccompat$nightVision();

    void npccompat$setNightVision(boolean enabled);

    /** Detection range in the dark without night vision goggles. */
    int npccompat$darkRange();

    void npccompat$setDarkRange(int range);

    /** Runtime (not saved): updated about once a second on the server. */
    boolean npccompat$inDark();

    boolean npccompat$goggles();

    void npccompat$setState(boolean inDark, boolean goggles);
}

package dev.sonnn.wintertide.music;

import java.util.List;

/**
 * Built-in library of 20 royalty-free / Public Domain winter & New Year melodies,
 * synthesized into warm polyphonic stereo PCM (music box, winter piano, celesta, soft pad + stereo reverb).
 * 100% copyright-free for Modrinth distribution and adds zero megabytes to the mod JAR.
 */
public final class BuiltInTrackLibrary {

    public enum Timbre {
        MUSIC_BOX,
        WINTER_PIANO,
        CELESTA,
        SOFT_BELLS,
        WARM_PAD
    }

    public record BuiltInTrack(
            String id,
            String title,
            String subtitle,
            int bpm,
            Timbre timbre,
            int[] melodyNotes,   // MIDI note numbers (0 = rest)
            float[] melodyBeats, // duration in beats
            int[] bassNotes      // chord root MIDI note per bar
    ) {}

    public static final int SAMPLE_RATE = 44100;

    private static final List<BuiltInTrack> TRACKS = List.of(
            // 1. Jingle Bells
            new BuiltInTrack("builtin:jingle_bells", "Jingle Bells", "Music Box", 126, Timbre.MUSIC_BOX,
                    new int[]{64,64,64, 64,64,64, 64,67,60,62,64, 65,65,65,65, 65,64,64,64, 64,62,62,64,62,67,
                              64,64,64, 64,64,64, 64,67,60,62,64, 65,65,65,65, 65,64,64,64, 67,67,65,62,60},
                    new float[]{1,1,2, 1,1,2, 1,1,1.5f,0.5f,4, 1,1,1.5f,0.5f, 1,1,1,1, 1,1,1,1,2,2,
                                1,1,2, 1,1,2, 1,1,1.5f,0.5f,4, 1,1,1.5f,0.5f, 1,1,1,1, 1,1,1,1,4},
                    new int[]{48, 48, 48, 48, 53, 48, 50, 55, 48, 48, 48, 48, 53, 48, 55, 48}),

            // 2. Silent Night
            new BuiltInTrack("builtin:silent_night", "Silent Night", "Winter Piano", 84, Timbre.WINTER_PIANO,
                    new int[]{67,69,67,64, 67,69,67,64, 74,74,71, 72,72,67,
                              69,69,72,71,69, 67,69,67,64, 69,69,72,71,69, 67,69,67,64,
                              74,74,77,74,71, 72,76, 72,67,64,67,65,62,60},
                    new float[]{1.5f,0.5f,1,3, 1.5f,0.5f,1,3, 2,1,3, 2,1,3,
                                2,1,1.5f,0.5f,1, 1.5f,0.5f,1,3, 2,1,1.5f,0.5f,1, 1.5f,0.5f,1,3,
                                2,1,1.5f,0.5f,1, 3,3, 1,1,1,1.5f,0.5f,1,4},
                    new int[]{48, 48, 55, 48, 53, 48, 53, 48, 55, 48, 55, 48}),

            // 3. We Wish You a Merry Christmas
            new BuiltInTrack("builtin:merry_christmas", "We Wish You a Merry Christmas", "Festive Celesta", 132, Timbre.CELESTA,
                    new int[]{60, 65,65,67,65,64, 62,62,62, 67,67,69,67,65, 64,60,60,
                              69,69,70,69,67, 65,62,60,60, 62,67,64,65,
                              60, 65,65,65,64, 64,65,64,62,60, 67,69,67,65,72,60,60,60, 62,67,64,65},
                    new float[]{1, 1,0.5f,0.5f,0.5f,0.5f, 1,1,1, 1,0.5f,0.5f,0.5f,0.5f, 1,1,1,
                                1,0.5f,0.5f,0.5f,0.5f, 1,1,0.5f,0.5f, 1,1,1,3,
                                1, 1,1,1,2, 1,1,1,1,2, 1,1,1,1,1,1,0.5f,0.5f, 1,1,1,3},
                    new int[]{53, 50, 55, 48, 57, 50, 55, 53, 53, 48, 55, 53}),

            // 4. Deck the Halls
            new BuiltInTrack("builtin:deck_the_halls", "Deck the Halls", "Holiday Bells", 124, Timbre.SOFT_BELLS,
                    new int[]{67,65,64,62, 60,62,64,60, 62,64,65,62,64,62,60,59,60,
                              67,65,64,62, 60,62,64,60, 62,64,65,62,64,62,60,59,60,
                              62,64,65,62, 64,65,67,62, 64,65,67,69,71,72,71,69,67,
                              67,65,64,62, 60,62,64,60, 69,69,69,69,67,65,64,62,60},
                    new float[]{1.5f,0.5f,1,1, 1,1,1,1, 0.5f,0.5f,0.5f,0.5f,1.5f,0.5f,1,1,2,
                                1.5f,0.5f,1,1, 1,1,1,1, 0.5f,0.5f,0.5f,0.5f,1.5f,0.5f,1,1,2,
                                1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 0.5f,0.5f,1,0.5f,0.5f,1,1,1,2,
                                1.5f,0.5f,1,1, 1,1,1,1, 0.5f,0.5f,0.5f,0.5f,1.5f,0.5f,1,1,3},
                    new int[]{48, 53, 55, 48, 48, 53, 55, 48, 55, 48, 50, 55, 48, 53, 55, 48}),

            // 5. Carol of the Bells
            new BuiltInTrack("builtin:carol_of_the_bells", "Carol of the Bells", "Frost Chimes", 142, Timbre.SOFT_BELLS,
                    new int[]{70,69,70,67, 70,69,70,67, 70,69,70,67, 70,69,70,67,
                              74,72,74,70, 74,72,74,70, 79,79,79,77,75, 74,74,74,72,70,
                              72,72,72,74,72, 70,69,70,67, 62,64,66,67,69,70,72,74, 72,70,
                              70,69,70,67, 70,69,70,67, 67,0},
                    new float[]{1,0.5f,0.5f,1, 1,0.5f,0.5f,1, 1,0.5f,0.5f,1, 1,0.5f,0.5f,1,
                                1,0.5f,0.5f,1, 1,0.5f,0.5f,1, 1,0.5f,0.5f,0.5f,0.5f, 1,0.5f,0.5f,0.5f,0.5f,
                                1,0.5f,0.5f,0.5f,0.5f, 1,0.5f,0.5f,1, 0.5f,0.5f,0.5f,0.5f,0.5f,0.5f,0.5f,0.5f, 1.5f,1.5f,
                                1,0.5f,0.5f,1, 1,0.5f,0.5f,1, 3,1},
                    new int[]{43, 41, 39, 38, 43, 41, 39, 38, 48, 43, 50, 43}),

            // 6. Dance of the Sugar Plum Fairy (Tchaikovsky, Public Domain)
            new BuiltInTrack("builtin:sugar_plum", "Sugar Plum Fairy", "Celesta", 104, Timbre.CELESTA,
                    new int[]{0,79,76,79, 78,75,76, 74,74,74, 73,73,73, 72,76,72,76, 71,0,
                              0,79,76,79, 78,81,79, 83,83,83, 82,82,82, 81,79,76,79, 76,0},
                    new float[]{1,0.5f,0.5f,1, 1,1,1, 0.5f,0.5f,1, 0.5f,0.5f,1, 0.5f,0.5f,0.5f,0.5f, 2,1,
                                1,0.5f,0.5f,1, 1,1,1, 0.5f,0.5f,1, 0.5f,0.5f,1, 0.5f,0.5f,0.5f,0.5f, 3,1},
                    new int[]{40, 47, 40, 45, 48, 47, 40, 47, 40, 48, 47, 40}),

            // 7. O Tannenbaum
            new BuiltInTrack("builtin:o_tannenbaum", "O Tannenbaum", "Fireside Piano", 96, Timbre.WINTER_PIANO,
                    new int[]{60, 65,65,65,67, 69,69,69, 69,67,69,70, 64,67,65,
                              60, 65,65,65,67, 69,69,69, 69,67,69,70, 64,67,65,
                              72,72,69,74, 72,72,70,70, 70,70,67,72, 70,70,69,69,
                              60, 65,65,65,67, 69,69,69, 69,67,69,70, 64,67,65},
                    new float[]{1, 1.5f,0.5f,1,1, 1.5f,0.5f,2, 0.5f,0.5f,1,1, 1,1,2,
                                1, 1.5f,0.5f,1,1, 1.5f,0.5f,2, 0.5f,0.5f,1,1, 1,1,2,
                                0.5f,0.5f,1,1.5f, 0.5f,0.5f,1,2, 0.5f,0.5f,1,1.5f, 0.5f,0.5f,1,2,
                                1, 1.5f,0.5f,1,1, 1.5f,0.5f,2, 0.5f,0.5f,1,1, 1,1,3},
                    new int[]{53, 53, 58, 48, 53, 53, 58, 48, 53, 58, 48, 53, 53, 58, 48, 53}),

            // 8. Greensleeves (What Child Is This)
            new BuiltInTrack("builtin:greensleeves", "Greensleeves", "Snowy Waltz", 98, Timbre.MUSIC_BOX,
                    new int[]{64, 67,69,71,72,71, 69,66,62,64,66, 67,64,64,63,64, 66,63,59,
                              64, 67,69,71,72,71, 69,66,62,64,66, 67,66,64,63,61,63, 64,64,
                              74, 74,73,71,69,66, 62,64,66,67,64,64,63,64, 66,63,59,
                              74, 74,73,71,69,66, 62,64,66,67,66,64,63,61,63, 64},
                    new float[]{1, 2,1,1.5f,0.5f,1, 2,1,1.5f,0.5f,1, 2,1,1.5f,0.5f,1, 2,1,2,
                                1, 2,1,1.5f,0.5f,1, 2,1,1.5f,0.5f,1, 1.5f,0.5f,1,1.5f,0.5f,1, 2,2,
                                3, 1.5f,0.5f,1,2,1, 1.5f,0.5f,1,2,1,1.5f,0.5f,1, 2,1,2,
                                3, 1.5f,0.5f,1,2,1, 1.5f,0.5f,1,1.5f,0.5f,1,1.5f,0.5f,1, 4},
                    new int[]{45, 43, 45, 40, 45, 43, 40, 45, 48, 43, 45, 40, 48, 43, 40, 45}),

            // 9. Auld Lang Syne (New Year's Eve Classic)
            new BuiltInTrack("builtin:auld_lang_syne", "Auld Lang Syne", "New Year's Eve", 92, Timbre.WINTER_PIANO,
                    new int[]{60, 65,65,65,69, 67,65,67,69, 65,65,69,72, 74,
                              74, 72,69,69,65, 67,65,67,69, 65,62,62,60, 65,
                              74, 72,69,69,65, 67,65,67,74, 72,69,69,72, 74,
                              74, 72,69,69,65, 67,65,67,69, 65,62,62,60, 65},
                    new float[]{1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 3,
                                1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 3,
                                1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 3,
                                1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 4},
                    new int[]{53, 48, 53, 58, 53, 48, 50, 53, 53, 48, 53, 58, 53, 48, 50, 53}),

            // 10. The First Noel
            new BuiltInTrack("builtin:first_noel", "The First Noel", "Pastoral Bells", 102, Timbre.SOFT_BELLS,
                    new int[]{64,62, 60,62,64,65, 67,69,71, 72,71,69, 67,69,71, 72,71,69, 67,69,71, 72,67,65, 64,
                              64,62, 60,62,64,65, 67,69,71, 72,71,69, 67,69,71, 72,71,69, 67,69,71, 72,67,65, 64,
                              64,62, 60,62,64,65, 67,72,71, 69,69, 67,72,71, 69,67,69, 71,72,67, 65,64},
                    new float[]{0.5f,0.5f, 1.5f,0.5f,0.5f,0.5f, 2,0.5f,0.5f, 1,1,1, 2,0.5f,0.5f, 1,1,1, 1,1,1, 1,1,1, 2,
                                0.5f,0.5f, 1.5f,0.5f,0.5f,0.5f, 2,0.5f,0.5f, 1,1,1, 2,0.5f,0.5f, 1,1,1, 1,1,1, 1,1,1, 2,
                                0.5f,0.5f, 1.5f,0.5f,0.5f,0.5f, 2,0.5f,0.5f, 2,1, 2,1,1, 1,1,1, 1,1,1, 1,3},
                    new int[]{48, 55, 53, 48, 53, 48, 55, 48, 48, 55, 53, 48}),

            // 11. O Holy Night
            new BuiltInTrack("builtin:o_holy_night", "O Holy Night", "Winter Nocturne", 78, Timbre.WARM_PAD,
                    new int[]{64,64,64,67, 67,69,69,65,69,72, 67,67,64,62,60, 64,65,67,65,62,60,
                              64,64,64,67, 67,69,69,65,69,72, 67,67,66,64,71, 67,69,71,72,71,67,
                              72,72,74,67, 72,72,74,67, 76,74,72,71,72,74, 72},
                    new float[]{1.5f,0.5f,1,2, 1,1,0.5f,0.5f,1,2, 1.5f,0.5f,1,1,2, 1,1,1,1,1,3,
                                1.5f,0.5f,1,2, 1,1,0.5f,0.5f,1,2, 1.5f,0.5f,1,1,2, 1,1,1,1,1,3,
                                2,1,2,1, 2,1,2,1, 1.5f,0.5f,1,1,1,1, 4},
                    new int[]{48, 53, 48, 55, 48, 53, 52, 55, 48, 55, 48, 55, 48}),

            // 12. Joy to the World
            new BuiltInTrack("builtin:joy_to_the_world", "Joy to the World", "Festive Chimes", 118, Timbre.CELESTA,
                    new int[]{72,71,69, 67,65, 64,62, 60, 67, 69, 69, 71, 71, 72,
                              72,72,71,69,67, 67,65,64, 72,72,71,69,67, 67,65,64,
                              64,64,64,64,64,65,67, 65,64,62,62,62,62,64,65, 64,62,60,72, 69,67,65,64,65,64,62,60},
                    new float[]{1,0.75f,0.25f, 1.5f,0.5f, 1,1, 1.5f,0.5f, 1.5f,0.5f, 1.5f,0.5f, 2,
                                0.5f,0.5f,0.5f,0.5f,0.75f, 0.25f,0.5f,0.5f, 0.5f,0.5f,0.5f,0.5f,0.75f, 0.25f,0.5f,0.5f,
                                0.5f,0.5f,0.5f,0.5f,0.25f,0.25f,1.5f, 0.25f,0.25f,0.5f,0.5f,0.5f,0.25f,0.25f,1.5f,
                                0.25f,0.25f,1,1, 0.75f,0.25f,0.5f,0.5f,0.5f,0.5f,1,3},
                    new int[]{48, 53, 55, 48, 53, 55, 48, 48, 55, 48, 53, 55, 48}),

            // 13. God Rest Ye Merry Gentlemen
            new BuiltInTrack("builtin:god_rest_ye", "God Rest Ye Merry", "Winter Hearth", 116, Timbre.WINTER_PIANO,
                    new int[]{64, 64,71,71,69,67, 66,64,62,64, 66,67,69,71,
                              64, 64,71,71,69,67, 66,64,62,64, 66,67,69,71,
                              72, 69,71,72,74,76, 71,69,67,64, 66,67,69,67,69,71,
                              72,71,71,69,67,66, 64,67,66,64, 69,67,69,71,72,71,69,67,66,64},
                    new float[]{1, 1,1,1,1,1, 1,1,1,1, 1,1,1,3,
                                1, 1,1,1,1,1, 1,1,1,1, 1,1,1,3,
                                1, 1,1,1,1,1, 1,1,1,1, 1,1,2,1,1,2,
                                1,1,1,1,1,1, 2,1,1,2, 1,0.5f,0.5f,1,1,1,1,1,1,3},
                    new int[]{40, 40, 48, 47, 40, 40, 48, 47, 45, 40, 47, 40, 45, 47, 40}),

            // 14. Away in a Manger
            new BuiltInTrack("builtin:away_in_a_manger", "Away in a Manger", "Snowfall Lullaby", 86, Timbre.MUSIC_BOX,
                    new int[]{67, 67,65,64, 64,62,60, 60,59,57, 55,
                              55, 55,57,55, 55,62,59, 57,60,64, 67,
                              67, 67,65,64, 64,62,60, 60,59,57, 55,
                              55, 65,64,62, 64,62,60, 62,57,59, 60},
                    new float[]{1, 1,1,1, 1,1,1, 1,1,1, 2,
                                1, 1,1,1, 1,1,1, 1,1,1, 2,
                                1, 1,1,1, 1,1,1, 1,1,1, 2,
                                1, 1,1,1, 1,1,1, 1,1,1, 4},
                    new int[]{48, 53, 55, 48, 55, 48, 53, 55, 48, 53, 55, 48}),

            // 15. Hark! The Herald Angels Sing
            new BuiltInTrack("builtin:hark_herald", "Hark! The Herald Angels", "Winter Chimes", 112, Timbre.SOFT_BELLS,
                    new int[]{60,65,65,64, 65,69,69,67, 72,72,72,70, 69,67,69,
                              60,65,65,64, 65,69,69,67, 72,67,67,64, 64,62,60,
                              72,72,72,65, 70,69,69,67, 72,72,72,65, 70,69,69,67,
                              74,74,74,72, 70,69,70, 67,69,70,72,65, 65,67,69,
                              74,74,74,72, 70,69,70, 67,69,70,72,65, 65,67,65},
                    new float[]{1,1,1.5f,0.5f, 1,1,1,1, 1,1,1.5f,0.5f, 1,1,2,
                                1,1,1.5f,0.5f, 1,1,1,1, 1,1,1.5f,0.5f, 1,1,2,
                                1,1,1,1, 1,1,1,1, 1,1,1,1, 1,1,1,1,
                                1,1,1,1, 1,1,2, 1,0.5f,0.5f,1.5f,0.5f, 1,1,2,
                                1,1,1,1, 1,1,2, 1,0.5f,0.5f,1.5f,0.5f, 1,1,3},
                    new int[]{53, 48, 53, 48, 53, 48, 55, 48, 53, 48, 58, 53, 58, 48, 53}),

            // 16. Snowfall Lullaby (Original Wintertide Composition)
            new BuiltInTrack("builtin:snowfall_lullaby", "Snowfall Lullaby", "Wintertide Original", 74, Timbre.WINTER_PIANO,
                    new int[]{69,72,76,74, 72,71,69,64, 65,69,72,71, 69,67,64,0,
                              69,72,76,79, 76,74,72,71, 72,71,69,67, 69,0,
                              77,76,74,72, 74,72,71,69, 72,71,69,64, 67,65,64,0,
                              69,72,76,74, 72,71,69,64, 65,67,69,72, 69},
                    new float[]{1,1,2,2, 1,1,2,2, 1,1,2,2, 1,1,3,1,
                                1,1,2,2, 1,1,2,2, 1,1,2,2, 3,1,
                                1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1.5f,0.5f,1,1, 1,1,2,1,
                                1,1,2,2, 1,1,2,2, 1,1,1,1, 4},
                    new int[]{45, 48, 41, 40, 45, 43, 41, 45, 41, 43, 48, 40, 45, 41, 43, 45}),

            // 17. Aurora Nocturne (Original Wintertide Composition)
            new BuiltInTrack("builtin:aurora_nocturne", "Aurora Nocturne", "Wintertide Original", 68, Timbre.WARM_PAD,
                    new int[]{62,69,74,76, 74,73,69,0, 67,71,74,78, 76,74,73,0,
                              74,78,81,79, 78,76,74,73, 71,74,76,74, 73,69,0,
                              62,66,69,74, 76,74,73,71, 69,71,73,76, 74},
                    new float[]{2,2,3,1, 2,2,3,1, 2,2,3,1, 2,2,3,1,
                                2,2,3,1, 1.5f,0.5f,2,2, 2,2,2,2, 2,3,1,
                                2,2,2,2, 2,1,1,2, 2,1,1,2, 5},
                    new int[]{50, 45, 43, 45, 50, 47, 43, 45, 50, 43, 45, 50}),

            // 18. Fireside Glow (Original Wintertide Composition)
            new BuiltInTrack("builtin:fireside_glow", "Fireside Glow", "Wintertide Original", 82, Timbre.WINTER_PIANO,
                    new int[]{60,64,67,72, 71,69,67,64, 65,69,72,74, 72,71,67,0,
                              64,67,72,76, 74,72,71,69, 67,65,64,62, 60,0,
                              69,72,76,72, 67,71,74,71, 65,69,72,69, 67,65,64,62,
                              60,64,67,72, 71,69,67,64, 62,65,67,64, 60},
                    new float[]{1,1,1,2, 1,1,1,2, 1,1,1,2, 1,1,2,1,
                                1,1,1,2, 1,1,1,2, 1,1,1,1, 3,1,
                                1,1,1.5f,0.5f, 1,1,1.5f,0.5f, 1,1,1.5f,0.5f, 1,1,1,1,
                                1,1,1,2, 1,1,1,2, 1,1,1,1, 4},
                    new int[]{48, 45, 41, 43, 48, 45, 41, 48, 45, 43, 41, 43, 48, 45, 43, 48}),

            // 19. Midnight Chimes (Original Wintertide Composition)
            new BuiltInTrack("builtin:midnight_chimes", "Midnight Chimes", "Wintertide Original", 94, Timbre.CELESTA,
                    new int[]{76,74,72,71, 72,76,79,0, 77,76,74,72, 74,71,67,0,
                              76,79,81,79, 77,76,74,72, 71,72,74,76, 72,0,
                              84,79,76,72, 81,77,74,69, 79,76,72,67, 74,71,67,71, 72},
                    new float[]{1,1,1,1, 1,1,2,1, 1,1,1,1, 1,1,2,1,
                                1,1,1.5f,0.5f, 1,1,1,1, 1,1,1,1, 3,1,
                                1,1,1,1, 1,1,1,1, 1,1,1,1, 1,1,1,1, 4},
                    new int[]{48, 48, 53, 55, 48, 53, 55, 48, 48, 53, 48, 55, 48}),

            // 20. Frostlight Waltz (Original Wintertide Composition)
            new BuiltInTrack("builtin:frostlight_waltz", "Frostlight Waltz", "Wintertide Original", 108, Timbre.MUSIC_BOX,
                    new int[]{67, 72,71,72, 76,74,72, 71,69,71, 74,72,71,
                              69,67,69, 72,71,69, 67,64,67, 72,0,
                              76,74,76, 79,77,76, 74,72,74, 77,76,74,
                              72,71,72, 76,74,71, 72,67,64, 60},
                    new float[]{1, 1,1,1, 2,0.5f,0.5f, 1,1,1, 2,0.5f,0.5f,
                                1,1,1, 2,0.5f,0.5f, 1,1,1, 2,1,
                                1,1,1, 2,0.5f,0.5f, 1,1,1, 2,0.5f,0.5f,
                                1,1,1, 1.5f,0.5f,1, 1,1,1, 4},
                    new int[]{48, 48, 55, 55, 45, 53, 48, 55, 48, 53, 55, 48, 53, 55, 48})
    );

    private BuiltInTrackLibrary() {}

    public static List<BuiltInTrack> all() {
        return TRACKS;
    }

    public static BuiltInTrack byId(String id) {
        for (BuiltInTrack t : TRACKS) {
            if (t.id().equals(id)) return t;
        }
        return null;
    }

    /**
     * Synthesizes a BuiltInTrack into warm 16-bit stereo PCM (44100 Hz) with polyphonic accompaniment
     * and gentle stereo hall reverb. Runs quickly off the render thread (~25-40ms per track).
     */
    public static byte[] synthesizeStereoPcm(BuiltInTrack track) {
        double secPerBeat = 60.0 / track.bpm();
        double totalBeats = 0;
        for (float b : track.melodyBeats()) totalBeats += b;
        // Play twice (intro/theme + softer octave shimmer repeat) + 2.5s reverb tail
        double singlePassSec = totalBeats * secPerBeat;
        double totalSec = singlePassSec * 2.0 + 2.6;
        int totalSamples = (int) Math.ceil(totalSec * SAMPLE_RATE);

        float[] left = new float[totalSamples];
        float[] right = new float[totalSamples];

        // 1. Render melody + gentle harmony across two passes
        for (int pass = 0; pass < 2; pass++) {
            double cursorSec = pass * singlePassSec;
            float passGain = pass == 0 ? 0.42f : 0.36f;
            for (int i = 0; i < track.melodyNotes().length; i++) {
                int midi = track.melodyNotes()[i];
                double durSec = track.melodyBeats()[i] * secPerBeat;
                if (midi > 0) {
                    addVoice(left, right, cursorSec, durSec + 0.45, midiToFreq(midi),
                            track.timbre(), passGain, -0.14f + 0.28f * (i % 2));
                    // On second pass add delicate music-box shimmer an octave higher on longer notes
                    if (pass == 1 && track.melodyBeats()[i] >= 1.5f) {
                        addVoice(left, right, cursorSec + 0.02, durSec + 0.6, midiToFreq(midi + 12),
                                Timbre.CELESTA, 0.13f, 0.22f);
                    }
                }
                cursorSec += durSec;
            }

            // 2. Warm chord accompaniment (root + fifth + soft tenth arpeggio)
            int[] bass = track.bassNotes();
            if (bass.length > 0) {
                double barSec = singlePassSec / bass.length;
                for (int b = 0; b < bass.length; b++) {
                    int root = bass[b];
                    if (root <= 0) continue;
                    double t0 = pass * singlePassSec + b * barSec;
                    addVoice(left, right, t0, barSec + 0.7, midiToFreq(root), Timbre.WARM_PAD, 0.17f, -0.25f);
                    addVoice(left, right, t0 + barSec * 0.25, barSec * 0.85, midiToFreq(root + 7), Timbre.WINTER_PIANO, 0.11f, 0.25f);
                    addVoice(left, right, t0 + barSec * 0.50, barSec * 0.75, midiToFreq(root + 12), Timbre.WINTER_PIANO, 0.09f, -0.10f);
                }
            }
        }

        // 3. Soft stereo Schroeder-like echo/reverb tail for cozy winter atmosphere
        int d1 = (int) (0.043 * SAMPLE_RATE);
        int d2 = (int) (0.071 * SAMPLE_RATE);
        int d3 = (int) (0.113 * SAMPLE_RATE);
        for (int i = d3; i < totalSamples; i++) {
            float rl = left[i - d1] * 0.24f + right[i - d2] * 0.17f + left[i - d3] * 0.11f;
            float rr = right[i - d1] * 0.24f + left[i - d2] * 0.17f + right[i - d3] * 0.11f;
            left[i] += rl;
            right[i] += rr;
        }

        // 4. Soft normalize & convert to 16-bit little-endian stereo PCM
        float peak = 0.001f;
        for (int i = 0; i < totalSamples; i++) {
            float a = Math.abs(left[i]);
            float b = Math.abs(right[i]);
            if (a > peak) peak = a;
            if (b > peak) peak = b;
        }
        float norm = Math.min(1.0f, 0.84f / peak);

        byte[] pcm = new byte[totalSamples * 4];
        int fadeSamples = Math.min(totalSamples / 8, SAMPLE_RATE);
        for (int i = 0; i < totalSamples; i++) {
            float env = 1.0f;
            if (i < 4410) env = i / 4410f;
            else if (i > totalSamples - fadeSamples) env = (totalSamples - i) / (float) fadeSamples;

            short sl = (short) Math.max(-32767, Math.min(32767, Math.round(left[i] * norm * env * 32767f)));
            short sr = (short) Math.max(-32767, Math.min(32767, Math.round(right[i] * norm * env * 32767f)));
            int idx = i * 4;
            pcm[idx] = (byte) (sl & 0xFF);
            pcm[idx + 1] = (byte) ((sl >>> 8) & 0xFF);
            pcm[idx + 2] = (byte) (sr & 0xFF);
            pcm[idx + 3] = (byte) ((sr >>> 8) & 0xFF);
        }
        return pcm;
    }

    private static void addVoice(float[] left, float[] right, double startSec, double durSec,
                                 double freq, Timbre timbre, float gain, float pan) {
        int start = Math.max(0, (int) (startSec * SAMPLE_RATE));
        int len = (int) (durSec * SAMPLE_RATE);
        int end = Math.min(left.length, start + len);
        if (start >= end) return;

        float lGain = gain * (0.5f - pan * 0.5f) * 1.414f;
        float rGain = gain * (0.5f + pan * 0.5f) * 1.414f;
        double twoPiF = Math.PI * 2.0 * freq / SAMPLE_RATE;

        double attackSec = switch (timbre) {
            case MUSIC_BOX, CELESTA -> 0.006;
            case SOFT_BELLS -> 0.010;
            case WINTER_PIANO -> 0.014;
            case WARM_PAD -> 0.22;
        };
        double decayRate = switch (timbre) {
            case MUSIC_BOX -> 3.6;
            case CELESTA -> 2.8;
            case SOFT_BELLS -> 2.1;
            case WINTER_PIANO -> 1.9;
            case WARM_PAD -> 0.55;
        };

        int attackSamples = Math.max(1, (int) (attackSec * SAMPLE_RATE));
        int releaseSamples = Math.min(len / 3, (int) (0.28 * SAMPLE_RATE));

        for (int i = start; i < end; i++) {
            int n = i - start;
            double t = n / (double) SAMPLE_RATE;
            double env = n < attackSamples ? (n / (double) attackSamples) : Math.exp(-decayRate * (t - attackSec));
            if (end - i < releaseSamples) {
                env *= (end - i) / (double) releaseSamples;
            }

            double phase = n * twoPiF;
            double sample = switch (timbre) {
                case MUSIC_BOX -> Math.sin(phase) * 0.72 + Math.sin(phase * 2.0) * 0.22 * Math.exp(-t * 6.0)
                        + Math.sin(phase * 3.0) * 0.09 * Math.exp(-t * 10.0);
                case CELESTA -> Math.sin(phase) * 0.78 + Math.sin(phase * 2.0) * 0.16 * Math.exp(-t * 4.5)
                        + Math.sin(phase * 4.0) * 0.07 * Math.exp(-t * 9.0);
                case SOFT_BELLS -> Math.sin(phase) * 0.65 + Math.sin(phase * 2.0) * 0.22
                        + Math.sin(phase * 2.756) * 0.10 * Math.exp(-t * 5.0);
                case WINTER_PIANO -> Math.sin(phase) * 0.68 + Math.sin(phase * 2.0) * 0.24 * Math.exp(-t * 2.5)
                        + Math.sin(phase * 3.0) * 0.10 * Math.exp(-t * 5.0);
                case WARM_PAD -> Math.sin(phase) * 0.62 + Math.sin(phase * 2.0) * 0.20
                        + Math.sin(phase * 0.5) * 0.24;
            };

            float v = (float) (sample * env);
            left[i] += v * lGain;
            right[i] += v * rGain;
        }
    }

    private static double midiToFreq(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }
}

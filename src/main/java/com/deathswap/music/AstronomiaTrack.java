package com.deathswap.music;

/** ASTRONOMIA 音符序列（由数据包解析生成，tick 以 20tps 计）。 */
final class AstronomiaTrack {

    static final double[] TICKS = {
            0.0, 4.444, 8.889, 13.333, 17.778, 22.222, 26.667, 31.111, 35.556, 40.0,
            44.444, 48.889, 53.333, 57.778, 62.222, 66.667, 71.111, 75.556, 80.0, 84.444,
            88.889, 93.333, 97.778, 102.222, 106.667, 111.111, 115.556, 120.0,
    };

    static final String[][] SOUNDS = {
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
            { "block.note_block.pling", "block.note_block.harp" },
    };

    static final float[][] PITCHES = {
            { 0.9439F, 0.9439F },
            { 0.9439F, 0.9439F },
            { 0.9439F, 0.9439F },
            { 0.9439F, 0.9439F },
            { 1.1892F, 1.1892F },
            { 1.1892F, 1.1892F },
            { 1.1892F, 1.1892F },
            { 1.1892F, 1.1892F },
            { 1.0595F, 1.0595F },
            { 1.0595F, 1.0595F },
            { 1.0595F, 1.0595F },
            { 1.0595F, 1.0595F },
            { 1.4142F, 1.4142F },
            { 1.4142F, 1.4142F },
            { 1.4142F, 1.4142F },
            { 1.4142F, 1.4142F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
            { 1.5874F, 1.5874F },
    };

    private AstronomiaTrack() {
    }
}

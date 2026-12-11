package net.caffeinemc.mods.lithium.common.world.chunk;

import jdk.incubator.vector.LongVector;
import jdk.incubator.vector.ShortVector;
import jdk.incubator.vector.VectorOperators;
import net.minecraft.util.SimpleBitStorage;

import java.nio.ByteOrder;

public final class ChunkPalettePacking {
    private static final int BLOCKS_PER_SECTION = 16 * 16 * 16;
    private static final boolean USE_NEON = "aarch64".equals(System.getProperty("os.arch"))
            && ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN
            && ModuleLayer.boot().findModule("jdk.incubator.vector").isPresent();
    private static volatile boolean neonUsed;

    private ChunkPalettePacking() {
    }

    public static boolean isNeonEnabled() {
        return USE_NEON;
    }

    public static boolean hasUsedNeon() {
        return neonUsed;
    }

    public static long[] pack(short[] values, int bits) {
        // A full section has at most 4096 palette entries, which fit in 12 bits.
        if (USE_NEON && values.length == BLOCKS_PER_SECTION && bits >= 4 && bits <= 12) {
            return Neon.pack(values, bits);
        }

        SimpleBitStorage storage = new SimpleBitStorage(bits, values.length);
        for (int i = 0; i < values.length; ++i) {
            storage.set(i, values[i]);
        }
        return storage.getRaw();
    }

    // Keep Vector API linkage here so launchers can omit the incubator module.
    private static final class Neon {
        private static final int LANES = ShortVector.SPECIES_128.length();

        static {
            // This class initializes on the first call to the vector packer.
            neonUsed = true;
        }

        private static long[] pack(short[] values, int bits) {
            if (bits == 4) {
                return packFourBitValues(values);
            }

            int valuesPerWord = Long.SIZE / bits;
            long[] result = new long[(values.length + valuesPerWord - 1) / valuesPerWord];
            int valueMask = (1 << bits) - 1;
            long evenMask = valueMask * 0x0000_0001_0000_0001L;
            long pairMask = (1L << (2 * bits)) - 1;
            long wordMask = -1L >>> (Long.SIZE - valuesPerWord * bits);

            int input = 0;
            int output = 0;
            int lastVectorStart = values.length - Math.max(valuesPerWord, LANES);
            for (; input <= lastVectorStart; input += valuesPerWord, ++output) {
                LongVector fields = ShortVector.fromArray(ShortVector.SPECIES_128, values, input).reinterpretAsLongs();

                // Each long lane starts with four shorts. Close the gaps to form two
                // adjacent pairs of IDs, then join the two pairs within each lane.
                LongVector pairs = fields.and(evenMask)
                        .or(fields.lanewise(VectorOperators.LSHR, Short.SIZE - bits).and(evenMask << bits));
                LongVector packed = pairs.and(pairMask)
                        .or(pairs.lanewise(VectorOperators.LSHR, Integer.SIZE - 2 * bits).and(pairMask << (2 * bits)));
                long word = packed.lane(0) | (packed.lane(1) << (4 * bits));

                // If a word holds more than eight IDs, append the rest. If it holds
                // fewer, the mask discards the extra IDs read by the vector load.
                for (int i = LANES; i < valuesPerWord; ++i) {
                    word |= (long) (values[input + i] & valueMask) << (i * bits);
                }
                result[output] = word & wordMask;
            }

            for (; output < result.length; ++output) {
                int end = Math.min(input + valuesPerWord, values.length);
                long word = 0;
                for (int i = end - 1; i >= input; --i) {
                    word = (word << bits) | (values[i] & valueMask);
                }
                result[output] = word;
                input = end;
            }
            return result;
        }

        private static long[] packFourBitValues(short[] values) {
            int valuesPerWord = 2 * LANES;
            long[] result = new long[values.length / valuesPerWord];
            for (int input = 0, output = 0; output < result.length; input += valuesPerWord, ++output) {
                LongVector low = packNibbles(values, input);
                LongVector high = packNibbles(values, input + LANES);
                result[output] = low.lane(0) | (low.lane(1) << 16) | (high.lane(0) << 32) | (high.lane(1) << 48);
            }
            return result;
        }

        private static LongVector packNibbles(short[] values, int offset) {
            LongVector fields = ShortVector.fromArray(ShortVector.SPECIES_128, values, offset)
                    .and((short) 0xf).reinterpretAsLongs();
            LongVector pairs = fields.or(fields.lanewise(VectorOperators.LSHR, 12)).and(0x0000_00ff_0000_00ffL);
            return pairs.or(pairs.lanewise(VectorOperators.LSHR, 24)).and(0xffffL);
        }
    }
}

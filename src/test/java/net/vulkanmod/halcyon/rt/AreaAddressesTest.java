package net.vulkanmod.halcyon.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/** AreaAddresses (docs/plans/M2/gbuffer.md): stable numbers, current address per area, the shading table encoding. */
class AreaAddressesTest {
    @Test
    void areasKeepTheirNumberAndFollowTheirBuffer() {
        int a = AreaAddresses.register(), b = AreaAddresses.register();
        assertNotEquals(a, b);
        AreaAddresses.set(a, 11);
        AreaAddresses.set(b, 22);
        ByteBuffer out = ByteBuffer.allocate(8 * (AreaAddresses.count())).order(ByteOrder.nativeOrder());
        AreaAddresses.snapshot(out, h -> h * 1000);
        assertEquals(11_000, out.getLong(a * 8));
        AreaAddresses.set(a, 33);   // the area's buffer was reallocated
        AreaAddresses.snapshot(out, h -> h * 1000);
        assertEquals(33_000, out.getLong(a * 8));
        assertEquals(22_000, out.getLong(b * 8));
        AreaAddresses.set(a, 0);    // freed: the shader sees 0 and skips the geometry
        AreaAddresses.snapshot(out, h -> h * 1000);
        assertEquals(0, out.getLong(a * 8));
    }

    @Test
    void entryEncodingSetsTheHighBitAndKeepsTheOffset() {
        long e = AreaAddresses.encode(5, 123_456);
        assertEquals(123_456, (int) e);
        assertEquals(0x80000005, (int) (e >>> 32));
        assertEquals(0, (int) (AreaAddresses.encode(0, 0) & 0xFFFFFFFFL));
        long entityAddress = 0x7FFF_1234_5678L;   // device addresses never have bit 63 or bit 31 of the high word set
        assertEquals(0, (int) (entityAddress >>> 32) & 0x80000000);
    }
}

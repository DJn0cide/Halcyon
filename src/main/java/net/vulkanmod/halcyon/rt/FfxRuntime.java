package net.vulkanmod.halcyon.rt;

import org.lwjgl.system.JNI;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.windows.WindowsLibrary;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * AMD's FidelityFX runtime, loaded from files the PLAYER supplies (docs/plans/M4/upscaler.md): Halcyon ships, bundles and downloads
 * none of it. Looks for {@code amd_fidelityfx_loader_vk.dll} and {@code amd_fidelityfx_upscaler_vk.dll} in {@code -Dhalcyon.fsr.dir}
 * (dev: -PhalcyonFsrDir) or {@code <game dir>/halcyon/fsr}. The runtime exports five C functions (ffxCreateContext, ffxDestroyContext,
 * ffxConfigure, ffxQuery, ffxDispatch), all taking pointers to chained descriptor structs; this class only loads them and calls them.
 * The structs are written by {@link FsrUpscaler} from the layouts of the SDK headers (ffx_api.h, vk/ffx_api_vk.h, ffx_upscale.h).
 */
final class FfxRuntime {
    static final String LOADER = "amd_fidelityfx_loader_vk.dll", UPSCALER = "amd_fidelityfx_upscaler_vk.dll", FRAMEGEN = "amd_fidelityfx_framegeneration_vk.dll";
    /** Descriptor type ids (ffx_api.h, ffx_upscale.h, vk/ffx_api_vk.h). */
    static final long T_QUERY_GET_VERSIONS = 4, T_OVERRIDE_VERSION = 5,
            T_CREATE_UPSCALE = 0x00010000L, T_DISPATCH_UPSCALE = 0x00010001L, T_CREATE_UPSCALE_VERSION = 0x0001000bL,
            T_CREATE_BACKEND_VK = 0x01000003L;
    /** FFX_UPSCALER_VERSION of the headers this was written against: (4 << 22) | (1 << 12) | 2. */
    static final int UPSCALER_VERSION = (4 << 22) | (1 << 12) | 2;

    private static boolean tried, ok;
    private static String problem = "not loaded";
    private static String where = "";
    private static SharedLibrary loader, upscaler, frameGen;   // the last one only for frame generation; absent: the rest works as always
    private static long fnCreate, fnDestroy, fnConfigure, fnQuery, fnDispatch;

    private FfxRuntime() {}

    static Path[] searchDirs() {
        String p = System.getProperty("halcyon.fsr.dir");
        Path game = Path.of("halcyon", "fsr").toAbsolutePath();
        return p == null || p.isBlank() ? new Path[]{game} : new Path[]{Path.of(p).toAbsolutePath(), game};
    }

    /** Where the files should go, for the tooltip. */
    static String hint() { return searchDirs()[searchDirs().length - 1] + " (" + LOADER + ", " + UPSCALER + ")"; }

    static String frameGenHint() { return searchDirs()[searchDirs().length - 1] + " (" + LOADER + ", " + UPSCALER + ", " + FRAMEGEN + ")"; }

    /** Whether all files for frame generation lie there; asked before the device is made, which then gets queues for it. */
    static boolean frameGenFiles() {
        for (Path dir : searchDirs()) if (Files.isRegularFile(dir.resolve(LOADER)) && Files.isRegularFile(dir.resolve(UPSCALER))) return Files.isRegularFile(dir.resolve(FRAMEGEN));
        return false;
    }
    static boolean frameGenLoaded() { return frameGen != null; }

    static String problem() { return ok ? null : problem; }
    static String loadedFrom() { return where; }

    /** Loads the runtime once; false (with {@link #problem()}) when the files are missing or do not load. */
    static synchronized boolean load() {
        if (tried) return ok;
        tried = true;
        for (Path dir : searchDirs()) {
            Path l = dir.resolve(LOADER), u = dir.resolve(UPSCALER);
            if (!Files.isRegularFile(l) || !Files.isRegularFile(u)) continue;
            try {
                if (!System.getProperty("os.name", "").toLowerCase().contains("win")) { problem = "the FSR runtime is a Windows DLL"; return false; }
                upscaler = new WindowsLibrary(u.toString());   // first: the loader then finds it already in the process by name
                if (Files.isRegularFile(dir.resolve(FRAMEGEN))) frameGen = new WindowsLibrary(dir.resolve(FRAMEGEN).toString());
                loader = new WindowsLibrary(l.toString());
                fnCreate = loader.getFunctionAddress("ffxCreateContext");
                fnDestroy = loader.getFunctionAddress("ffxDestroyContext");
                fnConfigure = loader.getFunctionAddress("ffxConfigure");
                fnQuery = loader.getFunctionAddress("ffxQuery");
                fnDispatch = loader.getFunctionAddress("ffxDispatch");
                if (fnCreate == 0 || fnDestroy == 0 || fnQuery == 0 || fnDispatch == 0) { problem = "the runtime lacks the ffx entry points"; return false; }
                where = dir.toString();
                ok = true;
                problem = null;
                return true;
            } catch (Throwable t) {
                problem = "the runtime did not load: " + t.getMessage();
                return false;
            }
        }
        problem = "AMD's FidelityFX runtime is not installed: put " + LOADER + " and " + UPSCALER + " into " + searchDirs()[searchDirs().length - 1];
        return false;
    }

    static int createContext(long ctxSlot, long desc) { return JNI.callPPPI(ctxSlot, desc, 0L, fnCreate); }
    static int destroyContext(long ctxSlot) { return JNI.callPPI(ctxSlot, 0L, fnDestroy); }
    static int query(long ctxSlotOrNull, long desc) { return JNI.callPPI(ctxSlotOrNull, desc, fnQuery); }
    static int configure(long ctxSlot, long desc) { return JNI.callPPI(ctxSlot, desc, fnConfigure); }
    static int dispatch(long ctxSlot, long desc) { return JNI.callPPI(ctxSlot, desc, fnDispatch); }
}

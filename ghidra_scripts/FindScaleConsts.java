//Scan raw memory + PPC lis/ori pairs for coordinate scale constants, decompile containing functions.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.mem.Memory;
import ghidra.program.model.mem.MemoryBlock;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

public class FindScaleConsts extends GhidraScript {

    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\scale_consts.txt");
        File outC = new File("C:\\Users\\user\\smeg\\analysis_out\\scale_consts_decompiled.c");
        Memory mem = currentProgram.getMemory();

        // name -> int32 value
        Map<String, Integer> ints = new LinkedHashMap<>();
        ints.put("2^32/360 (11930464)", 11930464);
        ints.put("2^32/360+1 (11930465)", 11930465);
        ints.put("2^24/360 (46603)", 46603);
        ints.put("2^28/360 (745654)", 745654);
        ints.put("1e7", 10000000);
        ints.put("3600000", 3600000);
        ints.put("36000000", 36000000);
        ints.put("0x31000000", 0x31000000);

        // float / double candidates
        Map<String, byte[]> raw = new LinkedHashMap<>();
        double[] dvals = {11930464.711111, 8.381903171539307E-8, 1e-5, 1e-7, 1e-6, 0.00001, 360.0 / 4294967296.0, 180.0 / 2147483648.0, 1.0 / 11930464.711111};
        for (double d : dvals) {
            raw.put("dbl " + d, ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(d).array());
            raw.put("flt " + d, ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putFloat((float) d).array());
        }
        for (Map.Entry<String, Integer> e : ints.entrySet()) {
            raw.put("int " + e.getKey(), ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(e.getValue()).array());
        }

        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        java.util.Set<Function> funcs = new java.util.LinkedHashSet<>();

        try (PrintWriter pw = new PrintWriter(out)) {
            for (MemoryBlock block : mem.getBlocks()) {
                if (!block.isInitialized()) continue;
                byte[] b = new byte[(int) block.getSize()];
                try { block.getBytes(block.getStart(), b); } catch (Exception ex) { continue; }
                pw.println("// block " + block.getName() + " " + block.getStart() + " size=" + b.length);

                for (Map.Entry<String, byte[]> e : raw.entrySet()) {
                    byte[] pat = e.getValue();
                    int hits = 0;
                    for (int i = 0; i + pat.length <= b.length; i++) {
                        boolean ok = true;
                        for (int j = 0; j < pat.length; j++) if (b[i + j] != pat[j]) { ok = false; break; }
                        if (ok) {
                            hits++;
                            if (hits <= 10) {
                                Address a = block.getStart().add(i);
                                pw.println("  RAW " + e.getKey() + " @ " + a);
                                Function f = currentProgram.getFunctionManager().getFunctionContaining(a);
                                if (f != null) funcs.add(f);
                            }
                        }
                    }
                    if (hits > 10) pw.println("  RAW " + e.getKey() + " total hits=" + hits);
                }

                // lis/ori|addi pairs
                for (Map.Entry<String, Integer> e : ints.entrySet()) {
                    int v = e.getValue();
                    int hi = (v >>> 16) & 0xFFFF, lo = v & 0xFFFF;
                    if (hi == 0) continue;
                    int hits = 0;
                    for (int i = 0; i + 4 <= b.length - 20; i += 4) {
                        int w = ((b[i] & 0xff) << 24) | ((b[i + 1] & 0xff) << 16) | ((b[i + 2] & 0xff) << 8) | (b[i + 3] & 0xff);
                        if ((w >>> 26) != 15 || (w & 0xFFFF) != hi) continue;
                        for (int k = 1; k <= 4; k++) {
                            int p = i + 4 * k;
                            int w2 = ((b[p] & 0xff) << 24) | ((b[p + 1] & 0xff) << 16) | ((b[p + 2] & 0xff) << 8) | (b[p + 3] & 0xff);
                            int op = w2 >>> 26;
                            if ((op == 24 || op == 14) && (w2 & 0xFFFF) == lo) {
                                hits++;
                                Address a = block.getStart().add(i);
                                pw.println("  LIS/ORI " + e.getKey() + " @ " + a);
                                Function f = currentProgram.getFunctionManager().getFunctionContaining(a);
                                if (f != null) funcs.add(f);
                                break;
                            }
                        }
                    }
                }
            }
            pw.println("FUNCS: " + funcs.size());
        }

        try (PrintWriter pw = new PrintWriter(outC)) {
            for (Function f : funcs) {
                pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                DecompileResults r = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
            }
        }
        decomp.dispose();
        println("done funcs=" + funcs.size());
    }
}

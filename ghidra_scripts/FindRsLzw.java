//Find PPC instructions with immediate 0x5253 ('RS' magic) or 256000 tile size; decompile containing functions and their callers.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.mem.Memory;
import ghidra.program.model.mem.MemoryBlock;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

public class FindRsLzw extends GhidraScript {

    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\rs_hits.txt");
        File outC = new File("C:\\Users\\user\\smeg\\analysis_out\\rs_hits_decompiled.c");
        Memory mem = currentProgram.getMemory();
        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter pw = new PrintWriter(out)) {
            for (MemoryBlock block : mem.getBlocks()) {
                if (!block.isInitialized() || !block.isExecute()) continue;
                byte[] b = new byte[(int) block.getSize()];
                try { block.getBytes(block.getStart(), b); } catch (Exception ex) { continue; }
                for (int i = 0; i + 4 <= b.length; i += 4) {
                    int w = ((b[i] & 0xff) << 24) | ((b[i + 1] & 0xff) << 16) | ((b[i + 2] & 0xff) << 8) | (b[i + 3] & 0xff);
                    int op = w >>> 26;
                    int lo = w & 0xFFFF;
                    String why = null;
                    if (lo == 0x5253 && (op == 14 || op == 11 || op == 10 || op == 24 || op == 15)) why = "imm 0x5253 op=" + op;
                    else if (op == 15 && lo == 0x0003) {
                        // lis rX,3 followed by ori/addi 0xE800 or 0xE800-0x10000
                        for (int k = 1; k <= 4 && i + 4 * (k + 1) <= b.length; k++) {
                            int p = i + 4 * k;
                            int w2 = ((b[p] & 0xff) << 24) | ((b[p + 1] & 0xff) << 16) | ((b[p + 2] & 0xff) << 8) | (b[p + 3] & 0xff);
                            if ((w2 >>> 26) == 24 && (w2 & 0xFFFF) == 0xE800) { why = "lis3/ori E800 (256000)"; break; }
                        }
                    } else if (op == 15 && lo == 0x0004) {
                        for (int k = 1; k <= 4 && i + 4 * (k + 1) <= b.length; k++) {
                            int p = i + 4 * k;
                            int w2 = ((b[p] & 0xff) << 24) | ((b[p + 1] & 0xff) << 16) | ((b[p + 2] & 0xff) << 8) | (b[p + 3] & 0xff);
                            if ((w2 >>> 26) == 14 && (w2 & 0xFFFF) == 0xE800) { why = "lis4/addi -0x1800 (256000)"; break; }
                        }
                    }
                    if (why != null) {
                        Address a = block.getStart().add(i);
                        Function f = currentProgram.getFunctionManager().getFunctionContaining(a);
                        pw.println(a + " " + why + " in " + (f == null ? "none" : f.getName() + "@" + f.getEntryPoint()));
                        if (f != null) funcs.add(f);
                    }
                }
            }
            pw.println("FUNCS " + funcs.size());
        }
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        try (PrintWriter pw = new PrintWriter(outC)) {
            int n = 0;
            for (Function f : funcs) {
                if (n++ > 25) break;
                pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                DecompileResults r = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
            }
        }
        decomp.dispose();
        println("done " + funcs.size());
    }
}

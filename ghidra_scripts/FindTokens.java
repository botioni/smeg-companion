//Find NUL-delimited exact tokens (file-extension / folder names) and decompile functions referencing them.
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
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

public class FindTokens extends GhidraScript {
    static final Set<String> TOK = new HashSet<>(Arrays.asList(
        "DRL", "DPL", "DEG", "DRS", "DPS", "DSS", "RID", "NAMETOP", "INSCIV", "LZW", "TOP", "S_C",
        "LANE.DAT", "JUNCTION.DAT", "DCN", "DCP", "_DET.DRS", "_EX", "DET", "%03d%03d", "%s%03d%s",
        "/TOP", "/INSCIV", "/LET", "/CAT", "/IND"));

    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\tokens_hits.txt");
        File outC = new File("C:\\Users\\user\\smeg\\analysis_out\\tokens_decompiled.c");
        Memory mem = currentProgram.getMemory();
        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter pw = new PrintWriter(out)) {
            for (MemoryBlock block : mem.getBlocks()) {
                if (!block.isInitialized()) continue;
                byte[] b = new byte[(int) block.getSize()];
                try { block.getBytes(block.getStart(), b); } catch (Exception ex) { continue; }
                int s = 0;
                for (int i = 0; i <= b.length; i++) {
                    if (i == b.length || b[i] == 0) {
                        int len = i - s;
                        if (len >= 2 && len <= 24) {
                            boolean printable = true;
                            for (int k = s; k < i; k++) if (b[k] < 32 || b[k] > 126) { printable = false; break; }
                            if (printable) {
                                String t = new String(b, s, len, "ISO-8859-1");
                                if (TOK.contains(t)) {
                                    Address a = block.getStart().add(s);
                                    ReferenceIterator it = currentProgram.getReferenceManager().getReferencesTo(a);
                                    int n = 0;
                                    StringBuilder fl = new StringBuilder();
                                    while (it.hasNext()) {
                                        Reference r = it.next();
                                        Function f = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                                        n++;
                                        if (f != null) { funcs.add(f); fl.append(f.getName()).append(' '); }
                                    }
                                    pw.println(a + " '" + t + "' refs=" + n + " " + fl);
                                }
                            }
                        }
                        s = i + 1;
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
                if (n++ > 20) break;
                pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                DecompileResults r = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
            }
        }
        decomp.dispose();
        println("done " + funcs.size());
    }
}

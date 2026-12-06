//Xrefs to addresses given as script args (hex, no 0x), then decompile each referencing function. Output: analysis_out\xrefs_<first>.c
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

public class XrefsToAddrs extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] args = getScriptArgs();
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\xrefs_" + args[0] + ".c");
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter pw = new PrintWriter(out)) {
            for (String a : args) {
                Address addr = toAddr(Long.parseLong(a, 16));
                pw.println("// ===== TARGET " + addr + " =====");
                ReferenceIterator it = currentProgram.getReferenceManager().getReferencesTo(addr);
                int n = 0;
                while (it.hasNext()) {
                    Reference r = it.next();
                    Function f = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                    pw.println("//   from " + r.getFromAddress() + " in " + (f == null ? "(none)" : f.getName() + " @ " + f.getEntryPoint()));
                    if (f != null) funcs.add(f);
                    n++;
                }
                pw.println("//   refs: " + n);
            }
            pw.println("// DECOMPILING " + funcs.size() + " functions");
            for (Function f : funcs) {
                pw.println("// ===== FUNCTION " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                try {
                    DecompileResults res = decomp.decompileFunction(f, 90, new ConsoleTaskMonitor());
                    pw.println(res != null && res.decompileCompleted() ? res.getDecompiledFunction().getC() : "// DECOMPILE FAILED");
                } catch (Exception e) { pw.println("// EXCEPTION " + e); }
            }
        }
        decomp.dispose();
        println("Wrote " + out);
    }
}

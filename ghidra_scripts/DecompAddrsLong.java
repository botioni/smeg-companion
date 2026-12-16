//Decompile functions at addresses given as script args (hex, no 0x). Output: analysis_out\decomp_<first>.c
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;

public class DecompAddrsLong extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] args = getScriptArgs();
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\decompL_" + args[0] + ".c");
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        try (PrintWriter pw = new PrintWriter(out)) {
            for (String a : args) {
                Address addr = toAddr(Long.parseLong(a, 16));
                Function f = currentProgram.getFunctionManager().getFunctionContaining(addr);
                if (f == null) {
                    pw.println("// no function at " + a);
                    continue;
                }
                pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                DecompileResults r = decomp.decompileFunction(f, 1500, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
            }
        }
        decomp.dispose();
        println("done");
    }
}

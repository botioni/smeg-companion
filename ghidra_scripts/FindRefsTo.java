//Find references to given addresses (hex args) and decompile containing functions.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

public class FindRefsTo extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] args = getScriptArgs();
        String outDir = "C:\\Users\\user\\smeg\\analysis_out";
        new File(outDir).mkdirs();
        File outFile = new File(outDir, "refs_" + args[0] + ".c");
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter pw = new PrintWriter(new FileWriter(outFile))) {
            for (String h : args) {
                Address a = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(h, 16));
                pw.println("// ===== refs to " + h + " =====");
                ReferenceIterator it = currentProgram.getReferenceManager().getReferencesTo(a);
                while (it.hasNext()) {
                    Reference r = it.next();
                    Address from = r.getFromAddress();
                    Function f = currentProgram.getFunctionManager().getFunctionContaining(from);
                    pw.println("//   from " + from + " in " + (f == null ? "?" : f.getName()));
                    if (f != null) funcs.add(f);
                }
            }
            for (Function f : funcs) {
                pw.println("\n// ===== " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                DecompileResults res = decomp.decompileFunction(f, 60, monitor);
                if (res.decompileCompleted()) pw.println(res.getDecompiledFunction().getC());
                else pw.println("// decompile failed");
            }
        }
        println("wrote " + outFile + " funcs=" + funcs.size());
    }
}

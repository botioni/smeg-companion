//Find functions that WRITE given global symbols (args) and decompile them (deduped).
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

public class FindSymWrites extends GhidraScript {
    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\symwrites.c");
        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter log = new PrintWriter(new File("C:\\Users\\user\\smeg\\analysis_out\\symwrites.log"))) {
            for (String name : getScriptArgs()) {
                SymbolIterator si = currentProgram.getSymbolTable().getSymbols(name);
                int n = 0;
                while (si.hasNext()) {
                    Symbol s = si.next();
                    ReferenceIterator it = currentProgram.getReferenceManager().getReferencesTo(s.getAddress());
                    while (it.hasNext()) {
                        Reference r = it.next();
                        Function f = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                        log.println(name + " @" + s.getAddress() + " ref " + r.getReferenceType() + " from " + r.getFromAddress() + " in " + (f == null ? "none" : f.getName()));
                        if (f != null && (r.getReferenceType().isWrite())) { funcs.add(f); n++; }
                    }
                }
                log.println(name + " writers: " + n);
            }
        }
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        try (PrintWriter pw = new PrintWriter(out)) {
            int k = 0;
            for (Function f : funcs) {
                if (k++ > 10) break;
                pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " size=" + f.getBody().getNumAddresses() + " =====");
                DecompileResults r = decomp.decompileFunction(f, 90, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
            }
        }
        decomp.dispose();
        println("done " + funcs.size());
    }
}

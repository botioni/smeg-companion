//Decompile functions by symbol name (args). Writes analysis_out/builtins_<name>.c
//@category SMEG
import ghidra.app.decompiler.*;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import java.io.*;
public class DecompFuncByName extends GhidraScript {
    public void run() throws Exception {
        DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
        PrintWriter pw = new PrintWriter(new FileWriter("C:\\Users\\user\\smeg\\analysis_out\\builtins_decomp.c"));
        for (String want : getScriptArgs()) {
            SymbolIterator it = currentProgram.getSymbolTable().getAllSymbols(true);
            boolean found = false;
            while (it.hasNext()) {
                Symbol s = it.next();
                if (s.getName().equals(want)) {
                    Function f = currentProgram.getFunctionManager().getFunctionAt(s.getAddress());
                    if (f == null && s.getObject() instanceof Function) f = (Function)s.getObject();
                    if (f != null) {
                        pw.println("// ===== " + want + " @ " + f.getEntryPoint() + " =====");
                        DecompileResults r = di.decompileFunction(f, 90, monitor);
                        pw.println(r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// fail");
                        found = true;
                    }
                }
            }
            if (!found) pw.println("// NOT FOUND " + want);
        }
        pw.close();
    }
}

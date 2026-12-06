//List all functions (name, entry, size) of the current program to analysis_out\funcs_<program>.txt
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.listing.FunctionIterator;

import java.io.File;
import java.io.PrintWriter;

public class ListFuncs extends GhidraScript {
    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\funcs_" + currentProgram.getName().replaceAll("[^A-Za-z0-9._-]", "_") + ".txt");
        try (PrintWriter pw = new PrintWriter(out)) {
            FunctionIterator it = currentProgram.getFunctionManager().getFunctions(true);
            while (it.hasNext()) {
                Function f = it.next();
                pw.println(f.getEntryPoint() + " " + f.getBody().getNumAddresses() + " " + f.getName(true));
            }
        }
        println("done");
    }
}

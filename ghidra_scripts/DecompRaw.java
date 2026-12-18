//Disassemble + decompile functions in a raw (no-analysis) program at given hex addresses. Output: analysis_out\raw_<first>.c
//@category SMEG
import ghidra.app.cmd.disassemble.DisassembleCommand;
import ghidra.app.cmd.function.CreateFunctionCmd;
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.address.AddressSet;
import ghidra.program.model.listing.Function;
import ghidra.util.task.ConsoleTaskMonitor;
import java.io.File;
import java.io.PrintWriter;

public class DecompRaw extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] args = getScriptArgs();
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\raw_" + args[0] + ".c");
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        try (PrintWriter pw = new PrintWriter(out)) {
            for (String a : args) {
                Address addr = toAddr(Long.parseLong(a, 16));
                Function f = currentProgram.getFunctionManager().getFunctionAt(addr);
                if (f == null) {
                    new DisassembleCommand(addr, null, true).applyTo(currentProgram, monitor);
                    new CreateFunctionCmd(addr).applyTo(currentProgram, monitor);
                    f = currentProgram.getFunctionManager().getFunctionAt(addr);
                }
                if (f == null) { pw.println("// no function at " + a); continue; }
                pw.println("// ===== " + a + " =====");
                DecompileResults r = decomp.decompileFunction(f, 120, new ConsoleTaskMonitor());
                pw.println(r != null && r.decompileCompleted() ? r.getDecompiledFunction().getC() : "// FAILED");
                pw.flush();
            }
        }
        decomp.dispose();
        println("done");
    }
}

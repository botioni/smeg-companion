//Dump disassembly of ALL functions to analysis_out/asm_all.txt (call targets annotated)
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import java.io.*;
public class DumpAllAsm extends GhidraScript {
    public void run() throws Exception {
        PrintWriter pw = new PrintWriter(new BufferedWriter(new FileWriter("C:/Users/user/smeg/analysis_out/asm_all.txt"), 1<<20));
        FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
        while (fi.hasNext()) {
            Function f = fi.next();
            pw.println("; ===== " + f.getName() + " @ " + f.getEntryPoint());
            InstructionIterator it = currentProgram.getListing().getInstructions(f.getBody(), true);
            while (it.hasNext()) {
                Instruction in = it.next();
                StringBuilder sb = new StringBuilder(String.format("%08x  %s", in.getAddress().getOffset(), in.toString()));
                if (in.getFlowType().isCall()) for (Reference r : in.getReferencesFrom()) {
                    Symbol s = currentProgram.getSymbolTable().getPrimarySymbol(r.getToAddress());
                    if (s != null) sb.append("   ; ").append(s.getName());
                }
                pw.println(sb);
            }
        }
        pw.close();
    }
}

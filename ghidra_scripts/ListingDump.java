//Dump disassembly of functions at addrs with call/symbol annotations. Output analysis_out/asm_<first>.txt
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import java.io.*;
public class ListingDump extends GhidraScript {
    public void run() throws Exception {
        String[] args = getScriptArgs();
        PrintWriter pw = new PrintWriter("C:/Users/user/smeg/analysis_out/asm_" + args[0] + ".txt");
        for (String a : args) {
            Function f = currentProgram.getFunctionManager().getFunctionContaining(toAddr(Long.parseLong(a, 16)));
            if (f == null) continue;
            pw.println("; ===== " + f.getName() + " @ " + f.getEntryPoint());
            InstructionIterator it = currentProgram.getListing().getInstructions(f.getBody(), true);
            while (it.hasNext()) {
                Instruction in = it.next();
                StringBuilder sb = new StringBuilder(String.format("%08x  %s", in.getAddress().getOffset(), in.toString()));
                for (Reference r : in.getReferencesFrom()) {
                    Symbol s = currentProgram.getSymbolTable().getPrimarySymbol(r.getToAddress());
                    if (s != null) sb.append("   ; ").append(s.getName());
                }
                pw.println(sb);
            }
        }
        pw.close();
    }
}

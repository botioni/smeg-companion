//Decompile functions at addrs; print errors and function body size. Output analysis_out/decompE_<first>.c
//@category SMEG
import ghidra.app.decompiler.*;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import java.io.*;
public class DecompErr extends GhidraScript {
    public void run() throws Exception {
        String[] args = getScriptArgs();
        PrintWriter pw = new PrintWriter("C:/Users/user/smeg/analysis_out/decompE_" + args[0] + ".c");
        DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
        for (String a : args) {
            Address ad = toAddr(Long.parseLong(a, 16));
            Function f = currentProgram.getFunctionManager().getFunctionContaining(ad);
            if (f == null) { pw.println("// no function at " + a); continue; }
            pw.println("// ===== " + f.getName() + " @ " + f.getEntryPoint() + " body=" + f.getBody().getNumAddresses() + " ranges=" + f.getBody().getNumAddressRanges());
            DecompileResults r = null; String used = "";
            for (String st : new String[]{"decompile","normalize","firstpass","register"}) {
                di.closeProgram(); di.openProgram(currentProgram); di.setSimplificationStyle(st);
                r = di.decompileFunction(f, 1500, monitor); used = st;
                pw.println("// style " + st + " -> " + r.decompileCompleted() + " " + r.getErrorMessage());
                pw.flush(); if (r.decompileCompleted() && r.getDecompiledFunction() != null) break;
            }
            pw.println("// completed=" + r.decompileCompleted() + " timeout=" + r.isTimedOut() + " err=" + r.getErrorMessage());
            if (r.decompileCompleted() && r.getDecompiledFunction() != null) pw.println(r.getDecompiledFunction().getC());
        }
        pw.close();
    }
}

//Dump bytes of symbols (name:len) or raw addresses (0xADDR:len). Output analysis_out\dumpsyms.txt
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.symbol.*;
import java.io.*;
public class DumpSyms extends GhidraScript {
    public void run() throws Exception {
        PrintWriter pw = new PrintWriter("C:/Users/user/smeg/analysis_out/dumpsyms.txt");
        for (String a : getScriptArgs()) {
            String[] p = a.split(":"); int len = Integer.parseInt(p[1]);
            java.util.List<Address> addrs = new java.util.ArrayList<>();
            if (p[0].startsWith("0x")) addrs.add(toAddr(Long.parseLong(p[0].substring(2),16)));
            else { SymbolIterator it = currentProgram.getSymbolTable().getSymbols(p[0]); while (it.hasNext()) addrs.add(it.next().getAddress()); }
            for (Address ad : addrs) {
                byte[] b = getBytes(ad, len);
                StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format("%02x", x));
                pw.println(p[0] + " @ " + ad + " : " + sb);
            }
        }
        pw.close();
    }
}

//Apply a range of symbols from abs_symbols_base.txt to the current program (BT/DUN slice).
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

public class ApplyBcmSymbols extends GhidraScript {
    @Override
    protected void run() throws Exception {
        File f = new File("C:\\Users\\user\\AppData\\Local\\Temp\\navsym\\abs_symbols_base.txt");
        long lo = 0x016d0000L, hi = 0x01860000L;
        int nf = 0, skip = 0, fail = 0;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\s+");
                if (p.length < 3) continue;
                long a;
                try { a = Long.parseLong(p[0], 16); } catch (Exception e) { continue; }
                if (a < lo || a >= hi) continue;
                String typ = p[1];
                String name = p[2];
                if (!typ.equals("T") && !typ.equals("W")) continue;
                Address addr = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a);
                if (addr == null) continue;
                try {
                    if (getFunctionAt(addr) == null) {
                        disassemble(addr);
                        createFunction(addr, name);
                        nf++;
                    } else skip++;
                } catch (Exception e) { fail++; }
            }
        }
        println("ApplyBcmSymbols: functions=" + nf + " existing=" + skip + " failed=" + fail);
    }
}

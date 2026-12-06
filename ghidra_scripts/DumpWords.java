//Dump N 32-bit words at address (hex addr, count).
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
public class DumpWords extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] a = getScriptArgs();
        long addr = Long.parseLong(a[0], 16);
        int n = a.length > 1 ? Integer.parseInt(a[1]) : 8;
        Address base = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(addr);
        for (int i = 0; i < n; i++) {
            Address p = base.add(i*4L);
            int v = currentProgram.getMemory().getInt(p);
            println(String.format("%08x: %08x (%d)", p.getOffset(), v, v));
        }
    }
}

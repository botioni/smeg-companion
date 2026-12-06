//Dump raw bytes (as hex and as potential big-endian 32-bit words) around a given address.
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.mem.Memory;

public class DumpDataNear extends GhidraScript {

    static final String CENTER_ADDR = "0328270c";
    static final int BEFORE = 128;
    static final int AFTER = 256;

    @Override
    protected void run() throws Exception {
        Address center = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(CENTER_ADDR, 16));
        Address start = center.subtract(BEFORE);
        Memory mem = currentProgram.getMemory();

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < BEFORE + AFTER; i += 4) {
            Address a = start.add(i);
            try {
                byte[] b = new byte[4];
                mem.getBytes(a, b);
                long val = ((b[0] & 0xFFL) << 24) | ((b[1] & 0xFFL) << 16) | ((b[2] & 0xFFL) << 8) | (b[3] & 0xFFL);
                sb.append(a).append("  ").append(String.format("%08x", val));
                if (a.equals(center)) {
                    sb.append("   <== CENTER (string ptr target)");
                }
                sb.append("\n");
            } catch (Exception e) {
                sb.append(a).append("  <unreadable>\n");
            }
        }
        println(sb.toString());
    }
}

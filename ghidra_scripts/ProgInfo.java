//Print image base and memory blocks (for address mapping checks).
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.mem.MemoryBlock;
public class ProgInfo extends GhidraScript {
    @Override
    protected void run() throws Exception {
        println("imageBase=" + currentProgram.getImageBase());
        StringBuilder sb = new StringBuilder();
        for (MemoryBlock b : currentProgram.getMemory().getBlocks()) {
            sb.append(b.getName()).append(" ").append(b.getStart()).append("-").append(b.getEnd())
              .append(" file=").append(b.isInitialized()).append(" size=").append(b.getSize()).append("\n");
        }
        println(sb.toString());
        ghidra.program.model.address.Address a = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(0x3bc04);
        byte[] buf = new byte[8];
        currentProgram.getMemory().getBytes(a, buf);
        StringBuilder h = new StringBuilder();
        for (byte x : buf) h.append(String.format("%02x", x));
        println("bytes@3bc04=" + h);
        println("min=" + currentProgram.getMinAddress() + " max=" + currentProgram.getMaxAddress());
    }
}

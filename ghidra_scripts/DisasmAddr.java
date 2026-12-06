//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import java.io.*;
public class DisasmAddr extends GhidraScript {
  protected void run() throws Exception {
    String[] a=getScriptArgs();
    long s=Long.parseLong(a[0],16), e=Long.parseLong(a[1],16);
    PrintWriter pw=new PrintWriter(new File("C:/Users/user/smeg/analysis_out/disasm_"+a[0]+".txt"));
    Address ad=toAddr(s);
    while(ad!=null && ad.getOffset()<=e){
      Instruction i=currentProgram.getListing().getInstructionAt(ad);
      if(i==null){ad=ad.add(1);continue;}
      pw.println(ad+": "+i);
      ad=i.getMaxAddress().add(1);
    }
    pw.close();
  }
}

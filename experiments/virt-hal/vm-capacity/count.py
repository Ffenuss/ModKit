"""Lab-only aggregate TCG counters. No arbitrary HMP input or raw addresses."""
from pathlib import Path
p=Path(__file__).resolve().parents[1]/'waves-product/Machine.java'
s=p.read_text()
needle='sampleAt=sampleNow+30000;'
assert s.count(needle)==1
s=s.replace(needle,needle+r'''
                        try{
                            String report=send("human-monitor-command",new JSONObject().put("command-line","info jit")).getString("return");
                            int lines=0;
                            for(String row:report.split("\n")){
                                String key=row.trim().toLowerCase(java.util.Locale.ROOT);
                                if(key.matches("(gen code size|generated code size|tb count|tb flush count|tb invalidate count|tlb flush count|tb flushes|tb invalidations|code size|tcg code size)[ :0-9/().%]+")){
                                    android.util.Log.i("CostIO","jitMs="+(sampleNow-bootZero)+" "+key);
                                    lines++;
                                }
                            }
                            if(lines==0)android.util.Log.i("CostIO","no JIT counters");
                        }catch(Exception unavailable){android.util.Log.i("CostIO","HMP unavailable");}
''')
p.write_text(s)

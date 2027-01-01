# Only in the disposable stock-emulator job. Keep the same framing, pins and checks.
import sys,struct
from pathlib import Path
d=Path(sys.argv[1])
(d/'assets').mkdir()
for i,path in enumerate(sys.argv[2:]):
    data=Path(path).read_bytes()
    (d/f'assets/{i}.pkt').write_bytes(struct.pack('>4sBI',b'WAV1',i,len(data))+data)
src=Path(__file__).with_name("Transport.java").read_text()
(d/"Transport.java").write_text(src.split('    byte[] receive')[0]+"""
    byte[] receive(int i)throws Exception{
        try(DataInputStream input=new DataInputStream(getContext().getAssets().open(i+".pkt"))){
            return Gate.read(i,input);
        }
    }
}
""")

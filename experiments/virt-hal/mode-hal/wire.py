from pathlib import Path
import subprocess
src=Path("mode-hal/Bridge.java").read_text()
method=src[src.index("    static boolean valid"):src.index("    private static native String challenge")]
s='''class FormatCheck {
    static final String GAME="dev.modkit.waveskit.game";
'''+method.replace('"GAME_PIN"', '"b".repeat(64)')+'''
    public static void main(String[] args) {
        String q="a".repeat(32), h="b".repeat(64);
        String f="V1:"+q+":1:O:"+GAME+":2:"+h+":"+h+":base:"+h+":d09ed180d0b8d0b3d0b8d0bdd0b0d0bb:1020";
        assert !f.matches("[a-zA-Z0-9:-]+");
        assert valid(f,q);
        assert !valid(f.replace(GAME,"dev.modkit.other"),q);
        assert !valid(f.replace(".","/"),q);
        assert !valid(f.replace(h,"c".repeat(64)),q);
        assert !valid(f+"\\n",q);
        assert !valid(f,"0".repeat(32));
        System.out.println("PASS exact dotted ID and reject forged mode");
    }
}'''
Path("FormatCheck.java").write_text(s)
subprocess.run(["java","-ea","FormatCheck.java"],check=True)

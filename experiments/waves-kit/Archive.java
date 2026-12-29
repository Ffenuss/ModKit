package dev.modkit.waveskit.control;
final class Archive {
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(Integer.toHexString(256+(b&255)).substring(1));
        return s.toString();
    }
}

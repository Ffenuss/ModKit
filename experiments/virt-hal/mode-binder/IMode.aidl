package dev.modkit.mode;
interface IMode {
    String confirmed();
    String challenge(int protocol);
    boolean submit(String session, long sequence, long stamp, String frame);
}
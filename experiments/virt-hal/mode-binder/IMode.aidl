package dev.modkit.mode;
interface IMode {
    String challenge(int protocol);
    boolean submit(String session, long sequence, long stamp, String frame);
}
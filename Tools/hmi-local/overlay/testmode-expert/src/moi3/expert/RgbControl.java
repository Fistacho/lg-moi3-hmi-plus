package moi3.expert;

/** Packed LED colour, not the colour of the HMI skin. */
public interface RgbControl extends Control {
    int color(); // -1 means no readback
    void sendColor(int rgb);
}

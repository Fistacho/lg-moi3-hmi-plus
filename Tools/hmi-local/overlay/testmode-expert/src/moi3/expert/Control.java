package moi3.expert;

/** A reviewed control; selection is a request, status distinguishes readback from acknowledgement. */
public interface Control {
    String id();
    String label();
    String[] options();
    int selected();
    boolean available();
    String status();
    void select(int index);
}

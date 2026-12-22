package org.femto.crv;

public final class SpeedTest {
    public static void main(String[] args) {
        assert Speed.format(27, false).equals("97");
        assert Speed.format(27, true).equals("60");
        assert Speed.format(0, false).equals("0");
        assert Speed.format(Float.NaN, false).equals("—");
        assert Speed.format(-1, true).equals("—");
        assert Speed.usable(5999, 20);
        assert !Speed.usable(6000, 20);
        assert !Speed.usable(10, 101);
        assert !Speed.usable(-1001, 20);
    }
}

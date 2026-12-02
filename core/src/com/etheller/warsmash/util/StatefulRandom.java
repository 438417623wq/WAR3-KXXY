package com.etheller.warsmash.util;

import java.util.Random;

/** java.util.Random's specified 48-bit LCG with an explicit portable state. */
public final class StatefulRandom extends Random {
    private static final long serialVersionUID=1L;
    private static final long MULTIPLIER=0x5DEECE66DL, ADDEND=0xBL, MASK=(1L<<48)-1;
    private long state;
    public StatefulRandom(long seed){super(seed);}
    @Override public synchronized void setSeed(long seed){super.setSeed(seed);state=(seed^MULTIPLIER)&MASK;}
    @Override protected synchronized int next(int bits){state=(state*MULTIPLIER+ADDEND)&MASK;return (int)(state>>>(48-bits));}
    public synchronized long getState(){return state;}
    public synchronized void restoreState(long state){if((state&~MASK)!=0)throw new IllegalArgumentException("Invalid RNG state");super.setSeed(0);this.state=state;}
}

public final class ChecksumSmokeTest {
 public static void main(String[] args) throws Exception {
  byte[] data="123456789".getBytes("US-ASCII");
  com.etheller.warsmash.portable.CRC32C crc=new com.etheller.warsmash.portable.CRC32C();
  crc.update(data);if(crc.getValue()!=0xe3069283L)throw new AssertionError("CRC32C vector");
  crc.reset();crc.update(java.nio.ByteBuffer.wrap(data));if(crc.getValue()!=0xe3069283L)throw new AssertionError("CRC32C buffer vector");
  java.util.Random r=new java.util.Random(42);byte[] random=new byte[8193];r.nextBytes(random);
  java.util.zip.CRC32C reference=new java.util.zip.CRC32C();reference.update(random);crc.reset();crc.update(random);
  if(crc.getValue()!=reference.getValue())throw new AssertionError("CRC32C randomized reference");
  System.out.println("PASS: CRC32C standard vector, ByteBuffer, randomized JDK reference");
 }
}

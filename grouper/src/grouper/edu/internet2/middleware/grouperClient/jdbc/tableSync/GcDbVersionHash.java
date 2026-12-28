package edu.internet2.middleware.grouperClient.jdbc.tableSync;

import java.sql.Timestamp;

/**
 * 64 bit FNV-1a hash of the fields of a sync object that are compared to the database, used instead of a full copy of
 * the object to tell if it needs to be stored (GRP-7702).  A change is missed only if the hashes are equal, about 1 in
 * 2^64.  Start with {@link #START}, add each field, and end with {@link #finish(long)}
 */
public class GcDbVersionHash {

  /**
   * FNV-1a 64 bit offset basis, the hash before any field is added
   */
  public static final long START = 0xcbf29ce484222325L;

  /**
   * FNV-1a 64 bit prime
   */
  private static final long FNV_PRIME = 0x100000001b3L;

  /**
   * @param hash
   * @return the hash, never 0 since 0 means there is no db version
   */
  public static long finish(long hash) {
    return hash == 0L ? 1L : hash;
  }

  /**
   * @param hash
   * @param value
   * @return the hash with the 8 bytes of the value
   */
  public static long hash(long hash, long value) {
    for (int i = 0; i < 8; i++) {
      hash = (hash ^ (value & 0xff)) * FNV_PRIME;
      value >>>= 8;
    }
    return hash;
  }

  /**
   * @param hash
   * @param value
   * @return the hash with the length and characters of the value, or -1 if null
   */
  public static long hash(long hash, String value) {
    if (value == null) {
      return hash(hash, -1L);
    }
    hash = hash(hash, value.length());
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      hash = (hash ^ (c & 0xff)) * FNV_PRIME;
      hash = (hash ^ (c >>> 8)) * FNV_PRIME;
    }
    return hash;
  }

  /**
   * @param hash
   * @param value
   * @return the hash with the time and nanos of the value (what Timestamp.equals compares), or -1 if null
   */
  public static long hash(long hash, Timestamp value) {
    if (value == null) {
      return hash(hash, -1L);
    }
    return hash(hash(hash, value.getTime()), value.getNanos());
  }

}

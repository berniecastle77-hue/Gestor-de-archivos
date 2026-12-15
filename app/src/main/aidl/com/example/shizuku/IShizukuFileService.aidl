package com.example.shizuku;

interface IShizukuFileService {
    int getUid();
    String listDirectoryJson(String path, boolean showHidden);
    boolean exists(String path);
    boolean isDirectory(String path);
    long fileSize(String path);
    boolean mkdirs(String path);
    boolean renameOrMove(String srcPath, String dstPath);
    boolean copyPath(String srcPath, String dstPath);
    boolean deleteRecursively(String path);
    byte[] readChunk(String path, long offset, int length);
    boolean writeChunk(String path, in byte[] data, boolean append);
    String installApk(String path);
    void destroy();
}

package com.hyper.enhanced.root

internal interface RootShellExecutor {
    fun init()
    suspend fun isRootGranted(): Boolean
    suspend fun exec(vararg commands: String): RootCommandResult
    suspend fun writeFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult

    suspend fun writeDeviceProtectedFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult

    suspend fun writeSystemConfig(
        targetPath: String,
        content: String,
        dirMode: String = "700",
        fileMode: String = "600",
        keepRootOwner: Boolean = false
    ): RootCommandResult
}

internal object LibSuRootShellExecutor : RootShellExecutor {
    override fun init() = RootShell.init()
    override suspend fun isRootGranted(): Boolean = RootShell.isRootGranted()
    override suspend fun exec(vararg commands: String): RootCommandResult = RootShell.exec(*commands)
    override suspend fun writeFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = RootShell.writeFileForPackage(targetPackage, targetPath, content)

    override suspend fun writeDeviceProtectedFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = RootShell.writeDeviceProtectedFileForPackage(targetPackage, targetPath, content)

    override suspend fun writeSystemConfig(
        targetPath: String,
        content: String,
        dirMode: String,
        fileMode: String,
        keepRootOwner: Boolean
    ): RootCommandResult = RootShell.writeSystemConfig(
        targetPath = targetPath,
        content = content,
        dirMode = dirMode,
        fileMode = fileMode,
        keepRootOwner = keepRootOwner
    )
}

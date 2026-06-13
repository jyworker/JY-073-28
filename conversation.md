# 优化 Lucene 索引更新

> **Workspace:** /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28

---

**User**

在 SearchService 的 Lucene 索引更新中，当仓库包含大量二进制文件时，Tika 解析可能抛出 OutOfMemoryError 导致整个索引构建失败，需要增加文件大小限制、解析超时和错误隔离机制。

**Assistant**

我来帮你解决这个问题。首先让我探索代码库，找到 SearchService 和 Lucene 索引相关的代码。

### Relevant Code Snippets
1. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/service/SearchService.java:L104-L115
  — 该方法用于将文件内容添加到Lucene索引中，它是实现索引更新的核心部分，接收ScmItemDocument对象并将其转换为Lucene文档。

2. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/service/SearchService.java:L124-L136
  — 此方法负责提交所有索引更改并重置搜索器，使新的索引数据对搜索可见。它在索引更新后调用，以确保变更生效。

3. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/service/GitRepoService.java:L1095-L1120
  — 该方法处理构建Lucene索引，对项目历史中的提交进行遍历，并为每个文件内容提交到SearchService的索引队列中，通过submitItemToReindex方法实现索引更新。

4. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/service/GitRepoService.java:L1101-L1105
  — 在构建索引过程中，这个代码片段从ScmItem对象创建ScmItemDocument，并传递给SearchService的submitItemToReindex方法，完成Tika解析的内容索引过程。


让我读取相关文件来了解当前的实现细节。


让我继续查看相关的类，以便更好地理解整体架构。

让我再看看 ScmItem 和 ExtensionMap 的具体实现。



现在我已经充分了解了代码结构。让我创建任务计划并开始实现。

**问题分析：**
1. `ScmItemDocument.getContentMedatada()` 中 Tika 解析可能抛出 `OutOfMemoryError`
2. 当前只捕获了 `Exception`，没有捕获 `Error`（如 `OutOfMemoryError`）
3. 没有文件大小限制，大二进制文件可能导致内存溢出
4. 没有解析超时机制
5. 大文本文件也可能导致内存问题

现在开始实现。首先修改 `ScmItemDocument.java`，增加文件大小限制、解析超时、错误隔离和内容长度限制。


ScmItemDocument 的修改完成了。现在让我也检查一下 SearchService，看看是否需要额外的错误隔离保护。




现在让我也增强 SearchService 层面的错误隔离，并验证编译。




现在让我运行 Maven 编译来验证代码。






编译成功！让我更新任务状态。






所有修改已完成，代码编译通过。以下是本次增强的总结：

## 修改内容

### 1. [ScmItemDocument.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/data/ScmItemDocument.java)

**新增的保护机制：**

| 机制 | 配置值 | 说明 |
|------|--------|------|
| 二进制文件大小限制 | 10 MB | 超过此大小的二进制文件直接跳过 Tika 解析 |
| 文本文件大小限制 | 5 MB | 超过此大小的文本文件只索引前 5MB |
| 索引内容长度限制 | 500 KB | 无论文件大小，最终索引的 body 不超过 500KB |
| Tika 解析超时 | 30 秒 | 使用独立线程池执行解析，超时自动取消 |

**关键改进：**

1. **文件大小预检** - 在 `getContentMedatada()` 中先检查 `fileContent.length`，超过 `MAX_BINARY_FILE_SIZE` 直接返回空字符串，避免大文件进入 Tika 解析。

2. **解析超时机制** - 使用单线程守护线程池 `parseExecutor` 执行 Tika 解析，通过 `Future.get(timeout, unit)` 设置超时，超时后调用 `future.cancel(true)` 中断解析线程。

3. **错误隔离增强** - 构造函数中使用 `catch (Throwable t)` 捕获所有异常（包括 `OutOfMemoryError`、`StackOverflowError` 等 Error），确保单个文件解析失败不会导致整个索引构建崩溃。

4. **内容截断** - 文本和二进制解析结果都做长度截断，防止超大内容占用过多内存。

### 2. [SearchService.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-28/src/main/java/com/az/gitember/service/SearchService.java)

- `submitItemToReindex()` 方法也增强为捕获 `Throwable`，增加第二道防线
- 增加了 body 为 null 的空值保护

这些改进确保了当仓库包含大量二进制文件时，即使个别文件的 Tika 解析抛出 `OutOfMemoryError` 或耗时过长，整个索引构建过程也能继续进行，不会因为单个文件失败而完全中断。

---


package com.blcpgt.sdk.id.infra.adapter;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.NetworkInterface;

/**
 * 分散式雪花演算法主鍵生成器 (Twitter Snowflake ID Generator)
 * <p>
 * <b>【架構定位與設計背景】</b><br>
 * 本工具類別封裝於 {@code blcpgt-infra-starter-id}，直接實作 {@link IdGenerator} 介面，
 * 提供全微服務體系純 Java (Pure Java) 實作、零外部依賴、執行緒安全且具備高吞吐（單機每秒破 400 萬筆）之 64-bit 分散式唯一識別碼生成器。
 * </p>
 * <p>
 * <b>【為什麼在 Seata 分散式架構中捨棄資料庫自增 (AUTO_INCREMENT)？】</b><br>
 * 1. <b>避免打斷 JPA / Hibernate 批處理</b>：JPA 對於 {@code GenerationType.IDENTITY} 實體，
 * 被迫在 {@code persist()} 時立即執行單筆 SQL {@code INSERT} 以獲取回填主鍵，完全摧毀 JDBC Batching 批次效能。<br>
 * 2. <b>Seata AT 模式前置鏡像需求</b>：在發起全局事務前，實體聚合根必須具備確定性的業務主鍵，
 * 以利於後續在微服務呼叫鏈路（RPC / HTTP Header）、領域事件（Domain Event）與 {@code undo_log} 中精確鎖定記錄。<br>
 * 3. <b>捍衛 DDD 聚合根完整性</b>：聚合根在記憶體中建立之初（In-Memory Creation）就必須具備唯一標識符，
 * 而非落庫後才延遲賦予，確保領域模型生命週期不變性 (Invariants)。
 * </p>
 * <p>
 * <b>【64-bit 二進位結構佈局 (Bit Layout)】</b>
 * <pre>
 * +------+------------------------------------------+----------------+---------------+--------------------+
 * | 1bit |                 41bits                   |     5bits      |     5bits     |       12bits       |
 * +------+------------------------------------------+----------------+---------------+--------------------+
 * | 符號位| 時間戳毫秒差 (相對於自定義基準 Epoch)        | 資料中心機房 ID | 機器工作節點 ID| 毫秒內自增流水號   |
 * | (0)  | 0 ~ 2199023255551 (可用約 69.7 年)        | 0 ~ 31 (共32區)| 0 ~ 31 (共32台)| 0 ~ 4095 (4096筆)  |
 * +------+------------------------------------------+----------------+---------------+--------------------+
 * </pre>
 * </p>
 * <p>
 * <b>【時鐘回撥防禦機制 (Clock Drift Handling)】</b><br>
 * 當系統時間受 NTP（網路時間協議）伺服器同步校時而向後倒流時：
 * <ul>
 *   <li><b>微小時鐘抖動 (offset &le; 5ms)</b>：執行緒透過 {@link Object#wait(long)} 主動追平時間戳後繼續發號。</li>
 *   <li><b>重大時鐘回撥 (offset &gt; 5ms)</b>：立即拋出 {@link IllegalStateException} 硬性阻斷，拒絕發號以防重複 ID 污染金融資產數據。</li>
 * </ul>
 * </p>
 * <p>
 * <b>【節點識別碼自適應推算 (Adaptive Fingerprint)】</b><br>
 * 提供無參建構子，自動抓取本機網卡 MAC 位址與 JVM 作業系統進程 PID 計算機房與節點 ID，在容器化或本地測試無配置時自動保障不衝突。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class SnowflakeIdGenerator implements IdGenerator {

    /**
     * 自定義基準時間戳 (Custom Epoch)：2024-01-01 00:00:00 UTC (1704067200000L)
     */
    private final long twepoch = 1704067200000L;

    /**
     * 工作機器節點識別碼所佔用的位元數 (5 bits，支援 2^5 = 32 個節點)
     */
    private final long workerIdBits = 5L;

    /**
     * 資料中心機房識別碼所佔用的位元數 (5 bits，支援 2^5 = 32 個資料中心)
     */
    private final long datacenterIdBits = 5L;

    /**
     * 工作節點 ID 最大值 (31L)。
     */
    private final long maxWorkerId = ~(-1L << workerIdBits);

    /**
     * 資料中心 ID 最大值 (31L)。
     */
    private final long maxDatacenterId = ~(-1L << datacenterIdBits);

    /**
     * 毫秒內自增序列號所佔用的位元數 (12 bits，單一毫秒內支援 2^12 = 4096 個獨立序號)
     */
    private final long sequenceBits = 12L;

    /**
     * 工作節點 ID 向左偏移量 (12 位元)
     */
    private final long workerIdShift = sequenceBits;

    /**
     * 資料中心 ID 向左偏移量 (17 位元)
     */
    private final long datacenterIdShift = sequenceBits + workerIdBits;

    /**
     * 時間戳毫秒數向左偏移量 (22 位元)
     */
    private final long timestampLeftShift = sequenceBits + workerIdBits + datacenterIdBits;

    /**
     * 毫秒內序號遮罩碼 (Mask: 4095L / 0xFFF)
     */
    private final long sequenceMask = ~(-1L << sequenceBits);

    /**
     * 最大允許之時鐘回撥容忍毫秒數 (預設 5ms)
     */
    private static final long MAX_BACKWARD_MS = 5L;

    /**
     * 本節點分配之工作機器識別碼 (0 ~ 31)
     */
    private final long workerId;

    /**
     * 本節點分配之資料中心機房識別碼 (0 ~ 31)
     */
    private final long datacenterId;

    /**
     * 毫秒內自增序列號 (0 ~ 4095)，初始為 0L
     */
    private long sequence = 0L;

    /**
     * 上一次成功產生 ID 時的系統時間戳毫秒數 (初始為 -1L)
     */
    private long lastTimestamp = -1L;

    /**
     * 自適應無參建構子 (Adaptive Constructor)
     * <p>
     * 在未顯式配置環境變數或組態檔的情況下，自動採用本機硬體網卡 MAC 位址與 JVM 進程 PID 進行特徵計算，
     * 自動產生合法的 {@code datacenterId} 與 {@code workerId}，避免本機多微服務並行時發生碰撞。
     * </p>
     */
    public SnowflakeIdGenerator() {
        this.datacenterId = getDatacenterId(maxDatacenterId);
        this.workerId = getMaxWorkerId(datacenterId, maxWorkerId);
    }

    /**
     * 顯式指定節點識別碼之建構子 (Explicit Constructor)
     *
     * @param workerId     工作機器識別碼，合法範圍為 0 ~ 31
     * @param datacenterId 資料中心識別碼，合法範圍為 0 ~ 31
     * @throws IllegalArgumentException 當 workerId 或 datacenterId 超過 [0, 31] 邊界時拋出
     */
    public SnowflakeIdGenerator(long workerId, long datacenterId) {
        if (workerId > maxWorkerId || workerId < 0) {
            throw new IllegalArgumentException(
                    String.format("Worker ID 超出合法範圍！數值必須介於 0 與 %d 之間，當前傳入值: %d", maxWorkerId, workerId));
        }
        if (datacenterId > maxDatacenterId || datacenterId < 0) {
            throw new IllegalArgumentException(
                    String.format("Datacenter ID 超出合法範圍！數值必須介於 0 與 %d 之間，當前傳入值: %d", maxDatacenterId, datacenterId));
        }
        this.workerId = workerId;
        this.datacenterId = datacenterId;
    }

    /**
     * 取得下一個全域唯一分散式雪花 ID (Thread-Safe Distributed ID)
     *
     * @return 64 位元長整數唯一識別碼 (Positive Long ID)
     * @throws IllegalStateException 當偵測到嚴重的系統時鐘向後回撥（超過 5ms）時拋出
     */
    @Override
    public synchronized long nextId() {
        long timestamp = timeGen();

        // 階段一：時鐘回撥檢測與防禦處置
        if (timestamp < lastTimestamp) {
            long offset = lastTimestamp - timestamp;
            if (offset <= MAX_BACKWARD_MS) {
                try {
                    wait(offset << 1);
                    timestamp = timeGen();
                    if (timestamp < lastTimestamp) {
                        throw new IllegalStateException(String.format(
                                "時鐘回撥自旋等待後仍未追平時間戳！上次: %d, 當前: %d, 仍落後: %d ms",
                                lastTimestamp, timestamp, lastTimestamp - timestamp));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("時鐘回撥自旋等待線程被意外中斷", e);
                }
            } else {
                throw new IllegalStateException(String.format(
                        "偵測到系統時鐘嚴重向後回撥！拒絕產生 ID 以保障資料一致性。回撥偏差毫秒數: %d ms (上次: %d, 當前: %d)",
                        offset, lastTimestamp, timestamp));
            }
        }

        // 階段二：同一毫秒內序列號自增或跨毫秒歸零
        if (lastTimestamp == timestamp) {
            sequence = (sequence + 1) & sequenceMask;
            if (sequence == 0) {
                timestamp = tilNextMillis(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }

        lastTimestamp = timestamp;

        // 階段三：64 位元位移拼裝組合
        return ((timestamp - twepoch) << timestampLeftShift)
                | (datacenterId << datacenterIdShift)
                | (workerId << workerIdShift)
                | sequence;
    }

    private long tilNextMillis(long lastTimestamp) {
        long timestamp = timeGen();
        while (timestamp <= lastTimestamp) {
            timestamp = timeGen();
        }
        return timestamp;
    }

    private long timeGen() {
        return System.currentTimeMillis();
    }

    public long getWorkerId() {
        return workerId;
    }

    public long getDatacenterId() {
        return datacenterId;
    }

    private static long getDatacenterId(long maxDatacenterId) {
        long id = 0L;
        try {
            InetAddress ip = InetAddress.getLocalHost();
            NetworkInterface network = NetworkInterface.getByInetAddress(ip);
            if (network == null) {
                id = 1L;
            } else {
                byte[] mac = network.getHardwareAddress();
                if (mac != null) {
                    id = ((0x000000FF & (long) mac[mac.length - 2])
                            | (0x0000FF00 & (((long) mac[mac.length - 1]) << 8))) >> 6;
                    id = id % (maxDatacenterId + 1);
                }
            }
        } catch (Exception e) {
            id = 1L;
        }
        return id;
    }

    private static long getMaxWorkerId(long datacenterId, long maxWorkerId) {
        StringBuilder mpid = new StringBuilder();
        mpid.append(datacenterId);
        try {
            String name = ManagementFactory.getRuntimeMXBean().getName();
            if (!name.isEmpty()) {
                mpid.append(name.split("@")[0]);
            }
            return (mpid.toString().hashCode() & 0xffff) % (maxWorkerId + 1);
        } catch (Exception e) {
            return 1L;
        }
    }
}

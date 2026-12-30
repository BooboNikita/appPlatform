<template>
  <div class="perf-monitor-page">
    <div class="page-header">
      <div>
        <h2>启动与页面性能</h2>
        <p class="sub-title">
          仅统计冷启动（进程创建 → 首帧 / 首页数据可用）；冷启动独立上报，页面加载批量上报
        </p>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="perf-tabs">
      <!-- 1. 冷启动大盘 -->
      <el-tab-pane label="冷启动大盘" name="overview">
        <div class="toolbar">
          <el-radio-group v-model="overviewDays" @change="loadOverview">
            <el-radio-button :value="1">近 24 小时</el-radio-button>
            <el-radio-button :value="7">近 7 天</el-radio-button>
            <el-radio-button :value="30">近 30 天</el-radio-button>
          </el-radio-group>
          <el-button :loading="overviewLoading" @click="loadOverview">
            刷新
          </el-button>
        </div>

        <div class="stat-grid">
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">冷启动次数 / 设备数</div>
            <div class="stat-value">{{ launchStat.launchCount ?? 0 }}</div>
            <div class="stat-sub">设备 {{ launchStat.deviceCount ?? 0 }} 台</div>
          </el-card>
          <el-card shadow="never" class="stat-card highlight">
            <div class="stat-label">平均首页数据耗时（不含 Splash）</div>
            <div class="stat-value">{{ fmtMs(launchStat.avgHomeDataMs) }}</div>
            <div class="stat-sub">
              P90 {{ fmtMs(pct(homeDataPct, "p90")) }} / P95
              {{ fmtMs(pct(homeDataPct, "p95")) }}
            </div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">平均首帧耗时（进程创建起）</div>
            <div class="stat-value">{{ fmtMs(launchStat.avgFirstFrameMs) }}</div>
            <div class="stat-sub">P95 {{ fmtMs(pct(firstFramePct, "p95")) }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">完整冷启动到首页可用（含 Splash）</div>
            <div class="stat-value">{{ fmtMs(launchStat.avgHomeReadyMs) }}</div>
            <div class="stat-sub">P90 {{ fmtMs(pct(homeReadyPct, "p90")) }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">启动超时 / 异常次数</div>
            <div class="stat-value">{{ launchStat.abnormalCount ?? 0 }}</div>
            <div class="stat-sub">用户维度 {{ launchStat.userCount ?? 0 }}</div>
          </el-card>
        </div>

        <div class="two-col">
          <el-card shadow="never">
            <template #header>
              <div class="card-header">
                <span>首页数据耗时趋势（不含 Splash，ms）</span>
                <span class="muted">点击柱可查看具体时间点</span>
              </div>
            </template>
            <div v-if="launchTrend.length" class="bar-chart">
              <div
                v-for="(item, idx) in launchTrend"
                :key="item.timeBucket"
                class="bar-item"
                :title="`${item.timeBucket}\n平均耗时：${fmtMs(item.avgHomeDataMs)}\n启动次数：${item.launchCount}`"
              >
                <div
                  class="bar"
                  :style="{ height: barHeight(item.avgHomeDataMs, trendMax) }"
                />
                <div class="bar-label">{{ idx % labelStep === 0 ? shortBucket(item.timeBucket) : "" }}</div>
              </div>
            </div>
            <el-empty v-else description="暂无冷启动数据" :image-size="60" />
          </el-card>

          <el-card shadow="never">
            <template #header>
              <div class="card-header">
                <span>分组对比</span>
                <el-select
                  v-model="dimension"
                  style="width: 140px"
                  size="small"
                  @change="loadDimensions"
                >
                  <el-option label="App 版本" value="appVer" />
                  <el-option label="平台" value="platform" />
                  <el-option label="网络类型" value="networkType" />
                  <el-option label="设备型号" value="deviceModel" />
                </el-select>
              </div>
            </template>
            <el-table :data="dimensionList" size="small" max-height="220">
              <el-table-column prop="dimensionValue" label="分组" min-width="100" show-overflow-tooltip />
              <el-table-column prop="launchCount" label="启动次数" width="85" />
              <el-table-column label="首页数据均值" width="115">
                <template #default="{ row }">{{ fmtMs(row.avgHomeDataMs) }}</template>
              </el-table-column>
              <el-table-column label="首帧均值" width="105">
                <template #default="{ row }">{{ fmtMs(row.avgFirstFrameMs) }}</template>
              </el-table-column>
            </el-table>
          </el-card>
        </div>
      </el-tab-pane>

      <!-- 2. 页面加载分析 -->
      <el-tab-pane label="页面加载分析" name="pageStats">
        <el-form :inline="true" class="filter-form">
          <el-form-item label="时间范围">
            <el-select v-model="pageStatsQuery.days" style="width: 125px" @change="loadPageStats">
              <el-option label="近 24 小时" :value="1" />
              <el-option label="近 7 天" :value="7" />
              <el-option label="近 30 天" :value="30" />
            </el-select>
          </el-form-item>
          <el-form-item label="页面">
            <el-select v-model="pageStatsQuery.pageCode" clearable filterable placeholder="全部页面" style="width: 210px" @change="loadPageStats">
              <el-option v-for="item in candidates" :key="item.code" :label="`${item.name} (${item.code})`" :value="item.code" />
            </el-select>
          </el-form-item>
          <el-form-item label="平台">
            <el-select v-model="pageStatsQuery.platform" clearable placeholder="全部" style="width: 110px" @change="loadPageStats">
              <el-option label="Android" value="android" />
              <el-option label="iOS" value="ios" />
              <el-option label="鸿蒙" value="ohos" />
            </el-select>
          </el-form-item>
          <el-form-item label="子Tab/业务模块">
            <el-input v-model="pageStatsQuery.bizKey" clearable placeholder="bizKey 模糊匹配" style="width: 180px" @keyup.enter="loadPageStats" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="pageStatsLoading" @click="loadPageStats">查询</el-button>
          </el-form-item>
        </el-form>

        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="tip-alert"
          :title="`当前筛选共加载 ${dataPct.count ?? 0} 次；data_ready P50 ${fmtMs(dataPct.p50)} / P90 ${fmtMs(dataPct.p90)} / P95 ${fmtMs(dataPct.p95)}；慢阈值 ${savedConfig.slowThresholdMs} ms。WebView 业务排行看 bizKey 列（已去除 URL token 参数）。`"
        />

        <el-table :data="pageRank" border size="small" max-height="520" v-loading="pageStatsLoading">
          <el-table-column prop="pageCode" label="页面编码" min-width="155" show-overflow-tooltip />
          <el-table-column prop="pageName" label="名称" min-width="100" />
          <el-table-column prop="pageType" label="类型" width="85" />
          <el-table-column label="bizKey（子Tab/栏目/脱敏路径）" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ row.bizKey || "-" }}</template>
          </el-table-column>
          <el-table-column prop="loadCount" label="次数" width="75" />
          <el-table-column label="首帧均值" width="105">
            <template #default="{ row }">{{ fmtMs(row.avgFirstFrameMs) }}</template>
          </el-table-column>
          <el-table-column label="数据可用均值" width="115">
            <template #default="{ row }">{{ fmtMs(row.avgDataReadyMs) }}</template>
          </el-table-column>
          <el-table-column label="H5可见均值" width="110">
            <template #default="{ row }">{{ fmtMs(row.avgWebVisibleMs) }}</template>
          </el-table-column>
          <el-table-column label="慢加载率" width="95">
            <template #default="{ row }">
              <span :class="{ danger: ratio(row.slowCount, row.loadCount) > 20 }">
                {{ ratio(row.slowCount, row.loadCount) }}%
              </span>
            </template>
          </el-table-column>
          <el-table-column label="失败率" width="85">
            <template #default="{ row }">{{ ratio(row.failCount, row.loadCount) }}%</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="drillPage(row)">看明细</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 3. 原始记录 -->
      <el-tab-pane label="原始记录" name="records">
        <div class="toolbar">
          <el-radio-group v-model="recordMode" @change="onRecordModeChange">
            <el-radio-button value="launch">冷启动记录</el-radio-button>
            <el-radio-button value="page">页面加载记录</el-radio-button>
          </el-radio-group>
          <el-button @click="exportCsv">导出当前页 CSV</el-button>
        </div>

        <el-form :inline="true" class="filter-form">
          <el-form-item label="时间">
            <el-date-picker
              v-model="recordDateRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              style="width: 340px"
            />
          </el-form-item>
          <el-form-item label="用户名">
            <el-input v-model="recordQuery.userName" clearable style="width: 120px" @keyup.enter="loadRecords" />
          </el-form-item>
          <el-form-item label="平台">
            <el-select v-model="recordQuery.platform" clearable style="width: 105px">
              <el-option label="Android" value="android" />
              <el-option label="iOS" value="ios" />
              <el-option label="鸿蒙" value="ohos" />
            </el-select>
          </el-form-item>
          <el-form-item label="结果">
            <el-select v-model="recordQuery.resultStatus" clearable style="width: 115px">
              <el-option label="成功(0)" :value="0" />
              <el-option label="失败/超时(1)" :value="1" />
              <el-option label="中断(2)" :value="2" />
              <el-option label="中途退出(3)" :value="3" />
            </el-select>
          </el-form-item>
          <template v-if="recordMode === 'launch'">
            <el-form-item label="落地页">
              <el-select v-model="recordQuery.landingPage" clearable style="width: 125px">
                <el-option label="home" value="home" />
                <el-option label="login" value="login" />
                <el-option label="biometric" value="biometric" />
              </el-select>
            </el-form-item>
          </template>
          <template v-else>
            <el-form-item label="页面">
              <el-select v-model="recordQuery.pageCode" clearable filterable style="width: 195px">
                <el-option v-for="item in candidates" :key="item.code" :label="item.name" :value="item.code" />
              </el-select>
            </el-form-item>
            <el-form-item label="bizKey">
              <el-input v-model="recordQuery.bizKey" clearable style="width: 140px" />
            </el-form-item>
          </template>
          <el-form-item label="launchId">
            <el-input v-model="recordQuery.launchId" clearable style="width: 180px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="recordsLoading" @click="onQueryRecords">查询</el-button>
          </el-form-item>
        </el-form>

        <el-table v-if="recordMode === 'launch'" :data="launchRows" border size="small" v-loading="recordsLoading">
          <el-table-column type="expand">
            <template #default="{ row }">
              <div class="extra-box">extra: {{ row.extra || "-" }}；sessionId: {{ row.sessionId || "-" }}；deviceId: {{ row.deviceId || "-" }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="launchTimeStr" label="冷启动时间" width="170" />
          <el-table-column prop="landingPage" label="落地页" width="90" />
          <el-table-column prop="appVer" label="版本" width="85" />
          <el-table-column prop="platform" label="平台" width="80" />
          <el-table-column label="进程→main" width="95"><template #default="{ row }">{{ fmtMs(row.processToMainMs) }}</template></el-table-column>
          <el-table-column label="首帧" width="95"><template #default="{ row }">{{ fmtMs(row.firstFrameMs) }}</template></el-table-column>
          <el-table-column label="Splash" width="90"><template #default="{ row }">{{ fmtMs(row.splashMs) }}</template></el-table-column>
          <el-table-column label="解锁等待" width="100"><template #default="{ row }">{{ fmtMs(row.biometricWaitMs) }}</template></el-table-column>
          <el-table-column label="首页数据(剔Splash)" width="135"><template #default="{ row }">{{ fmtMs(row.homeDataMs) }}</template></el-table-column>
          <el-table-column label="完整到首页" width="105"><template #default="{ row }">{{ fmtMs(row.homeReadyMs) }}</template></el-table-column>
          <el-table-column prop="userName" label="用户名" width="110" show-overflow-tooltip />
          <el-table-column label="状态" width="75"><template #default="{ row }"><el-tag size="small" :type="row.resultStatus === 0 ? 'success' : 'warning'">{{ row.resultStatus }}</el-tag></template></el-table-column>
        </el-table>

        <el-table v-else :data="pageRows" border size="small" v-loading="recordsLoading">
          <el-table-column type="expand">
            <template #default="{ row }">
              <div class="extra-box">launchId: {{ row.launchId || "-" }}<br />recordId: {{ row.recordId }}<br />extra: {{ row.extra || "-" }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="loadTimeStr" label="加载时间" width="170" />
          <el-table-column prop="pageCode" label="页面编码" min-width="150" show-overflow-tooltip />
          <el-table-column label="bizKey" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ row.bizKey || "-" }}</template></el-table-column>
          <el-table-column label="首帧" width="90"><template #default="{ row }">{{ fmtMs(row.firstFrameMs) }}</template></el-table-column>
          <el-table-column label="数据可用" width="100"><template #default="{ row }">{{ fmtMs(row.dataReadyMs) }}</template></el-table-column>
          <el-table-column label="H5可见" width="100"><template #default="{ row }">{{ fmtMs(row.webVisibleMs) }}</template></el-table-column>
          <el-table-column label="H5完成" width="100"><template #default="{ row }">{{ fmtMs(row.webLoadStopMs) }}</template></el-table-column>
          <el-table-column prop="appVer" label="版本" width="80" />
          <el-table-column prop="platform" label="平台" width="75" />
          <el-table-column prop="networkType" label="网络" width="80" />
          <el-table-column label="结果" width="80"><template #default="{ row }"><el-tag size="small" :type="row.resultStatus === 0 ? 'success' : 'danger'">{{ row.resultStatus }}</el-tag></template></el-table-column>
        </el-table>

        <div class="pagination-wrap">
          <el-pagination
            background
            layout="total, sizes, prev, pager, next"
            :total="recordTotal"
            :current-page="recordPage.pageNum"
            :page-size="recordPage.pageSize"
            @current-change="onPageChange"
            @size-change="onSizeChange"
          />
        </div>
      </el-tab-pane>

      <!-- 4. 监控设置 -->
      <el-tab-pane label="监控设置" name="settings">
        <div class="settings-grid">
          <el-card shadow="never" v-loading="configLoading">
            <template #header><span>页面采集与开关（存 sys_config）</span></template>
            <el-form label-width="150px">
              <el-form-item label="页面性能采集总开关">
                <el-switch v-model="configForm.enabled" />
              </el-form-item>
              <el-form-item label="冷启动采集开关">
                <el-switch v-model="configForm.launchEnabled" />
              </el-form-item>
              <el-form-item label="页面抽样率">
                <el-input-number v-model="configForm.sampleRate" :min="0" :max="1" :step="0.05" />
                <span class="form-tip">冷启动始终 100% 采集</span>
              </el-form-item>
              <el-form-item label="慢页面阈值(ms)">
                <el-input-number v-model="configForm.slowThresholdMs" :min="100" :max="60000" :step="100" />
              </el-form-item>
              <el-form-item label="超时阈值(ms)">
                <el-input-number v-model="configForm.timeoutMs" :min="1000" :max="60000" :step="500" />
              </el-form-item>
              <el-form-item label="页面勾选">
                <div class="page-check-box">
                  <div class="check-summary">
                    已勾选 {{ configForm.pageCodes.length }} 个页面；编码串长度 {{ joinedCodesLength }}/480
                  </div>
                  <el-checkbox-group v-model="configForm.pageCodes">
                    <div v-for="group in candidateGroups" :key="group.name" class="check-group">
                      <div class="group-title">{{ group.name }}</div>
                      <el-checkbox v-for="item in group.items" :key="item.code" :value="item.code" class="page-check">
                        {{ item.name }}（{{ item.code }}）
                      </el-checkbox>
                    </div>
                  </el-checkbox-group>
                </div>
              </el-form-item>
              <el-form-item>
                <el-button type="primary" :loading="configSaving" :disabled="joinedCodesLength > 480" @click="onSaveConfig">保存设置</el-button>
                <el-button @click="loadConfig">重置</el-button>
              </el-form-item>
            </el-form>
          </el-card>

          <el-card shadow="never" class="orange-card">
            <template #header><span>页面批量上报参数（由 Orange 下发）</span></template>
            <el-alert type="success" :closable="false" show-icon title="批量值与上报间隔时间统一在 Orange 的 perf 分组维护" />
            <p class="orange-desc">
              支持下发 <code>page_batch_size</code>（满批条数，可设为 1～100）与
              <code>page_batch_interval_sec</code>（上报间隔秒数，默认 300 秒；到点队列非空即发，空队列不发）。
            </p>
            <pre class="json-preview">{{ orangeExample }}</pre>
            <div class="orange-actions">
              <el-button type="primary" @click="$router.push('/app/dynamic-config')">前往动态配置（Orange）维护</el-button>
              <el-button @click="refreshOrangeOnCurrentDeviceTip">查看生效说明</el-button>
            </div>
          </el-card>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  PERF_PAGE_CANDIDATES,
  getLaunchRecords,
  getLaunchTrend,
  getPageLoadRecords,
  getPageStats,
  getPerfConfig,
  getPerfDimensions,
  getPerfOverview,
  savePerfConfig,
  type PerfPageCandidate,
  type PerfTrackConfig,
} from "@/api/perfMonitor";

const candidates: PerfPageCandidate[] = PERF_PAGE_CANDIDATES;
const activeTab = ref("overview");

const fmtMs = (v: any) =>
  v === null || v === undefined || v === "" || Number.isNaN(Number(v))
    ? "-"
    : `${Math.round(Number(v))} ms`;
const ratio = (part: any, total: any) => {
  const t = Number(total || 0);
  if (!t) return 0;
  return Math.round((Number(part || 0) / t) * 1000) / 10;
};
const pct = (obj: any, key: string) => (obj ? obj[key] : null);
const cleanParams = (obj: Record<string, any>) => {
  const out: Record<string, any> = {};
  Object.entries(obj).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") out[k] = v;
  });
  return out;
};

// ---------- 冷启动大盘 ----------
const overviewDays = ref(7);
const overviewLoading = ref(false);
const overviewData = ref<Record<string, any>>({});
const launchTrend = ref<Record<string, any>[]>([]);
const dimension = ref("appVer");
const dimensionList = ref<Record<string, any>[]>([]);

const launchStat = computed(() => overviewData.value.launch || {});
const homeDataPct = computed(() => overviewData.value.launchPercentiles || {});
const homeReadyPct = computed(() => overviewData.value.homeReadyPercentiles || {});
const firstFramePct = computed(() => overviewData.value.firstFramePercentiles || {});
const trendMax = computed(() =>
  Math.max(1, ...launchTrend.value.map((i) => Number(i.avgHomeDataMs || 0))),
);
const labelStep = computed(() =>
  Math.max(1, Math.ceil(launchTrend.value.length / 10)),
);
const barHeight = (v: any, max: number) =>
  `${Math.max(4, Math.round((Number(v || 0) / max) * 110))}px`;
const shortBucket = (s: any) => String(s || "").replace(/^\d{4}-/, "");

const loadOverview = async () => {
  overviewLoading.value = true;
  try {
    const [ov, tr, dim] = await Promise.all([
      getPerfOverview(overviewDays.value),
      getLaunchTrend(overviewDays.value),
      getPerfDimensions({
        days: overviewDays.value,
        dimension: dimension.value,
        type: "launch",
      }),
    ]);
    overviewData.value = (ov as any).data || {};
    launchTrend.value = ((tr as any).data || []) as Record<string, any>[];
    dimensionList.value = ((dim as any).data?.list || []) as Record<string, any>[];
  } finally {
    overviewLoading.value = false;
  }
};
const loadDimensions = async () => {
  const dim = await getPerfDimensions({
    days: overviewDays.value,
    dimension: dimension.value,
    type: "launch",
  });
  dimensionList.value = ((dim as any).data?.list || []) as Record<string, any>[];
};

// ---------- 页面统计 ----------
const pageStatsLoading = ref(false);
const pageRank = ref<Record<string, any>[]>([]);
const dataPct = ref<Record<string, any>>({});
const pageStatsQuery = reactive({
  days: 7,
  pageCode: "",
  platform: "",
  bizKey: "",
});

const loadPageStats = async () => {
  pageStatsLoading.value = true;
  try {
    const res = await getPageStats(cleanParams({ ...pageStatsQuery }));
    const data = (res as any).data || {};
    pageRank.value = data.rank || [];
    dataPct.value = data.dataReadyPercentiles || {};
  } finally {
    pageStatsLoading.value = false;
  }
};

const drillPage = (row: Record<string, any>) => {
  recordMode.value = "page";
  recordQuery.pageCode = row.pageCode || "";
  recordQuery.bizKey = row.bizKey || "";
  recordPage.pageNum = 1;
  activeTab.value = "records";
  loadRecords();
};

// ---------- 原始记录 ----------
const recordMode = ref<"launch" | "page">("launch");
const recordDateRange = ref<any>(null);
const recordRows = ref<Record<string, any>[]>([]);
const launchRows = computed(() => (recordMode.value === "launch" ? recordRows.value : []));
const pageRows = computed(() => (recordMode.value === "page" ? recordRows.value : []));
const recordTotal = ref(0);
const recordsLoading = ref(false);
const recordPage = reactive({ pageNum: 1, pageSize: 20 });
const recordQuery = reactive<Record<string, any>>({
  userName: "",
  platform: "",
  resultStatus: undefined,
  landingPage: "",
  pageCode: "",
  bizKey: "",
  launchId: "",
});

const loadRecords = async () => {
  recordsLoading.value = true;
  try {
    const params = cleanParams({
      ...recordPage,
      ...recordQuery,
      startDate: recordDateRange.value?.[0],
      endDate: recordDateRange.value?.[1],
    });
    const res =
      recordMode.value === "launch"
        ? await getLaunchRecords(params)
        : await getPageLoadRecords(params);
    const data = (res as any).data || {};
    recordRows.value = data.list || [];
    recordTotal.value = Number(data.total || 0);
  } finally {
    recordsLoading.value = false;
  }
};
const onRecordModeChange = () => {
  recordPage.pageNum = 1;
  loadRecords();
};
const onQueryRecords = () => {
  recordPage.pageNum = 1;
  loadRecords();
};
const onPageChange = (p: number) => {
  recordPage.pageNum = p;
  loadRecords();
};
const onSizeChange = (s: number) => {
  recordPage.pageSize = s;
  recordPage.pageNum = 1;
  loadRecords();
};

const exportCsv = () => {
  const rows = recordRows.value;
  if (!rows.length) {
    ElMessage.warning("当前页没有可导出的数据");
    return;
  }
  const keys = Object.keys(rows[0]).filter((k) => k !== "extra");
  const escapeCell = (v: any) =>
    `"${String(v ?? "").replace(/"/g, '""')}"`;
  const csv = [
    keys.map(escapeCell).join(","),
    ...rows.map((r) => keys.map((k) => escapeCell(r[k])).join(",")),
  ].join("\r\n");
  const blob = new Blob(["\ufeff" + csv], { type: "text/csv;charset=utf-8;" });
  const link = document.createElement("a");
  link.href = URL.createObjectURL(blob);
  link.download = `perf_${recordMode.value}_${Date.now()}.csv`;
  link.click();
  URL.revokeObjectURL(link.href);
};

// ---------- 配置 ----------
const defaultConfig: PerfTrackConfig = {
  enabled: true,
  launchEnabled: true,
  pageCodes: [],
  sampleRate: 1,
  slowThresholdMs: 2000,
  timeoutMs: 10000,
};
const savedConfig = reactive<PerfTrackConfig>({ ...defaultConfig });
const configForm = reactive<PerfTrackConfig>({ ...defaultConfig });
const configLoading = ref(false);
const configSaving = ref(false);

const candidateGroups = computed(() => {
  const map = new Map<string, PerfPageCandidate[]>();
  candidates.forEach((item) => {
    if (!map.has(item.group)) map.set(item.group, []);
    map.get(item.group)!.push(item);
  });
  return Array.from(map.entries()).map(([name, items]) => ({ name, items }));
});
const joinedCodesLength = computed(() => configForm.pageCodes.join(",").length);
const orangeExample = `{
  "perf": {
    "page_batch_size": 30,
    "page_batch_interval_sec": 300,
    "page_batch_max_per_request": 50
  }
}`;

const loadConfig = async () => {
  configLoading.value = true;
  try {
    const res = await getPerfConfig();
    const data = (res as any).data || {};
    Object.assign(configForm, data, { pageCodes: [...(data.pageCodes || [])] });
    Object.assign(savedConfig, configForm, {
      pageCodes: [...configForm.pageCodes],
    });
  } finally {
    configLoading.value = false;
  }
};
const onSaveConfig = async () => {
  if (joinedCodesLength.value > 480) {
    ElMessage.warning("页面编码串超过 sys_config 长度限制（480 字符）");
    return;
  }
  configSaving.value = true;
  try {
    await savePerfConfig({
      enabled: configForm.enabled,
      launchEnabled: configForm.launchEnabled,
      pageCodes: [...configForm.pageCodes],
      sampleRate: configForm.sampleRate,
      slowThresholdMs: configForm.slowThresholdMs,
      timeoutMs: configForm.timeoutMs,
    });
    savedConfig.pageCodes = [...configForm.pageCodes];
    savedConfig.slowThresholdMs = configForm.slowThresholdMs;
    ElMessage.success("已保存，App 下次拉取配置后生效（缓存最多 5 秒）");
  } finally {
    configSaving.value = false;
  }
};
const refreshOrangeOnCurrentDeviceTip = () => {
  ElMessageBox.alert(
    "App 内 OrangeSDK 会读取本地缓存并自动定时刷新（现有默认每小时一次）。在 App 启动流程执行 OrangeSDK().init() 或调用 OrangeConfig.refresh() 后，配置回调会立即重排上报间隔定时器并检查满批队列。",
    "Orange 生效机制",
    { confirmButtonText: "知道了" },
  );
};

onMounted(() => {
  loadOverview();
  loadPageStats();
  loadRecords();
  loadConfig();
});
</script>

<style scoped>
.perf-monitor-page {
  padding: 16px;
}
.page-header h2 {
  margin: 0 0 6px;
  font-size: 20px;
}
.sub-title {
  margin: 0 0 12px;
  color: #909399;
  font-size: 13px;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}
.filter-form {
  margin-bottom: 6px;
}
.tip-alert {
  margin-bottom: 12px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.stat-card .stat-label {
  color: #606266;
  font-size: 13px;
}
.stat-card .stat-value {
  font-size: 26px;
  font-weight: 700;
  margin: 8px 0 4px;
  color: #303133;
}
.stat-card.highlight .stat-value {
  color: #409eff;
}
.stat-card .stat-sub {
  font-size: 12px;
  color: #909399;
}
.two-col {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 14px;
}
@media (max-width: 1200px) {
  .two-col,
  .settings-grid {
    grid-template-columns: 1fr !important;
  }
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.muted {
  color: #909399;
  font-size: 12px;
}
.bar-chart {
  height: 145px;
  display: flex;
  align-items: flex-end;
  gap: 4px;
  overflow-x: auto;
  padding-top: 10px;
}
.bar-item {
  flex: 1 0 16px;
  height: 135px;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  align-items: center;
}
.bar {
  width: 70%;
  min-width: 6px;
  background: #79bbff;
  border-radius: 3px 3px 0 0;
}
.bar:hover {
  background: #409eff;
}
.bar-label {
  font-size: 10px;
  color: #909399;
  white-space: nowrap;
  height: 18px;
}
.danger {
  color: #f56c6c;
  font-weight: 600;
}
.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
.extra-box {
  padding: 8px 18px;
  color: #606266;
  line-height: 1.7;
  word-break: break-all;
}
.settings-grid {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 16px;
  align-items: start;
}
.page-check-box {
  width: 100%;
  max-height: 420px;
  overflow-y: auto;
  border: 1px solid #ebeef5;
  border-radius: 4px;
  padding: 8px 12px;
}
.check-summary {
  color: #606266;
  font-size: 12px;
  margin-bottom: 8px;
}
.check-group {
  margin-bottom: 8px;
}
.group-title {
  font-weight: 600;
  font-size: 13px;
  margin-bottom: 4px;
}
.page-check {
  margin-right: 18px;
}
.form-tip {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}
.orange-desc {
  font-size: 13px;
  color: #606266;
  line-height: 1.8;
}
.json-preview {
  background: #f5f7fa;
  padding: 12px;
  border-radius: 4px;
  font-size: 13px;
  line-height: 1.6;
}
.orange-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>

import request from "@/utils/request";

export interface PageResult<T> {
  list: T[];
  total: number;
  pageNum: number;
  pageSize: number;
  pages?: number;
}

export interface PerfTrackConfig {
  enabled: boolean;
  launchEnabled: boolean;
  pageCodes: string[];
  sampleRate: number;
  slowThresholdMs: number;
  timeoutMs: number;
}

export interface PerfPageCandidate {
  code: string;
  name: string;
  group: string;
}

const prefix = "/api-app-perf";

export const PERF_PAGE_CANDIDATES: PerfPageCandidate[] = [
  { code: "TAB_HOME", name: "首页 Tab", group: "主框架与Tab" },
  { code: "TAB_TODO", name: "待办 Tab", group: "主框架与Tab" },
  { code: "TAB_CONTACTS", name: "通讯录 Tab", group: "主框架与Tab" },
  { code: "TAB_PROFILE", name: "我的 Tab", group: "主框架与Tab" },
  { code: "HOME_APPLY_MENU", name: "发起申请", group: "首页与监督业务" },
  { code: "HOME_NEWS_LIST", name: "新闻列表", group: "首页与监督业务" },
  { code: "HOME_NOTICE_LIST", name: "通知公告列表", group: "首页与监督业务" },
  { code: "HOME_DETAIL", name: "资讯/通知详情", group: "首页与监督业务" },
  { code: "WARN_DETAIL", name: "预警提示详情", group: "首页与监督业务" },
  { code: "CONTACT_DETAIL", name: "通讯录列表", group: "通讯录子页" },
  { code: "CONTACT_SEARCH", name: "通讯录搜索", group: "通讯录子页" },
  { code: "CONTACT_USER_DETAIL", name: "人员详情", group: "通讯录子页" },
  { code: "LOGIN", name: "登录页", group: "登录与通用" },
  { code: "BIOMETRIC", name: "生物识别", group: "登录与通用" },
  { code: "FEEDBACK", name: "问题反馈", group: "登录与通用" },
  { code: "FILE_MANAGER", name: "文件管理", group: "登录与通用" },
  { code: "PDF_VIEWER", name: "PDF预览", group: "登录与通用" },
  { code: "IMAGE_VIEWER", name: "图片预览", group: "登录与通用" },
  { code: "QR_SCAN", name: "扫码", group: "登录与通用" },
  { code: "MY_INFO", name: "我的信息", group: "登录与通用" },
  { code: "ACCOUNT", name: "账号信息", group: "登录与通用" },
  { code: "SETTING", name: "个人设置", group: "登录与通用" },
  { code: "ABOUT", name: "关于App", group: "登录与通用" },
  { code: "WEBVIEW_COMMON", name: "WebView容器（全部H5）", group: "WebView" },
];

export const getPerfConfig = () =>
  request.get<PerfTrackConfig>(`${prefix}/config/admin`);

export const savePerfConfig = (data: PerfTrackConfig) =>
  request.post<PerfTrackConfig>(`${prefix}/config/admin`, data);

export const getLaunchRecords = (params: Record<string, any>) =>
  request.get<PageResult<Record<string, any>>>(`${prefix}/launches`, { params });

export const getPageLoadRecords = (params: Record<string, any>) =>
  request.get<PageResult<Record<string, any>>>(`${prefix}/page-loads`, {
    params,
  });

export const getPerfOverview = (days: number) =>
  request.get<Record<string, any>>(`${prefix}/stats/overview`, {
    params: { days },
  });

export const getLaunchTrend = (days: number) =>
  request.get<Record<string, any>[]>(`${prefix}/stats/launch-trend`, {
    params: { days },
  });

export const getPageStats = (params: Record<string, any>) =>
  request.get<Record<string, any>>(`${prefix}/stats/page-rank`, { params });

export const getPerfDimensions = (params: Record<string, any>) =>
  request.get<Record<string, any>>(`${prefix}/stats/dimensions`, { params });

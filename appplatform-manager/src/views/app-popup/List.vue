<template>
  <div class="app-popup-list">
    <div class="action-container">
      <el-select v-model="env" style="width: 140px" @change="fetchConfig">
        <el-option label="生产 (prod)" value="prod" />
        <el-option label="测试 (test)" value="test" />
      </el-select>
      <div v-if="configItem" class="status-switch">
        <el-switch
          :model-value="configItem.enabled === 1"
          @change="handleToggleEnabled"
        />
        <span class="switch-text">{{
          configItem.enabled === 1
            ? "弹窗功能已启用"
            : "弹窗功能已停用（不下发）"
        }}</span>
      </div>
      <div class="status-switch">
        <el-switch
          v-model="startupEnabled"
          @change="handleToggleStartupEnabled"
        />
        <span class="switch-text">{{
          startupEnabled ? "弹窗总开关已开启" : "弹窗总开关已关闭（App端不弹）"
        }}</span>
      </div>
      <el-button
        v-if="configItem"
        type="primary"
        @click="handleAdd"
      >
        <el-icon><Plus /></el-icon>
        新增弹窗
      </el-button>
      <el-button
        v-else
        type="primary"
        :loading="initializing"
        @click="handleInitConfig"
      >
        <el-icon><Plus /></el-icon>
        初始化弹窗配置
      </el-button>
    </div>

    <el-alert
      v-if="configItem"
      class="tip-alert"
      type="info"
      :closable="false"
      show-icon
      title="弹窗内容通过 Orange 动态配置（popup.startup）下发：可关闭弹窗支持每日一次/每次显示两种频率；不可关闭弹窗每次启动都显示且无关闭按钮（用户只能退出App）；支持配置生效时间定时下发，后端按时间过滤"
    />

    <el-table
      v-loading="loading"
      :data="popupList"
      border
      style="width: 100%"
      empty-text="暂无弹窗内容，点击右上角新增"
    >
      <el-table-column prop="title" label="标题" min-width="140" />
      <el-table-column prop="content" label="内容" min-width="220">
        <template #default="{ row }">
          <span class="content-summary">{{ row.content }}</span>
        </template>
      </el-table-column>
      <el-table-column label="图片" width="90">
        <template #default="{ row }">
          <el-image
            v-if="row.imageUrl"
            :src="row.imageUrl"
            :preview-src-list="[row.imageUrl]"
            preview-teleported
            fit="cover"
            style="width: 56px; height: 40px; border-radius: 4px"
          >
            <template #error>
              <div class="image-error">加载失败</div>
            </template>
          </el-image>
          <span v-else class="text-muted">无</span>
        </template>
      </el-table-column>
      <el-table-column label="弹窗模式" width="130">
        <template #default="{ row }">
          <el-tag type="danger" v-if="row.closable === 0">不可关闭</el-tag>
          <el-tag type="success" v-else-if="row.showOncePerDay === 0">可关闭·多次</el-tag>
          <el-tag type="info" v-else>可关闭·每日一次</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="是否生效" width="100">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled === 1"
            @change="(val: string | number | boolean) => handleToggleActive(row, val as boolean)"
          />
        </template>
      </el-table-column>
      <el-table-column label="生效时间" width="200">
        <template #default="{ row }">
          <span v-if="row.startTime || row.endTime" class="time-text">
            {{ row.startTime || "不限" }} ~ {{ row.endTime || "不限" }}
          </span>
          <span v-else class="text-muted">长期</span>
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="80" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" size="small" @click="handleEdit(row)">
            编辑
          </el-button>
          <el-button type="danger" size="small" @click="handleDelete(row)">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      :title="dialogTitle"
      v-model="dialogVisible"
      width="560px"
      @close="resetForm"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" placeholder="弹窗标题" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="4"
            placeholder="弹窗正文内容"
          />
        </el-form-item>
        <el-form-item label="图片URL" prop="imageUrl">
          <el-input
            v-model="form.imageUrl"
            placeholder="选填，http(s) 图片直链"
          />
        </el-form-item>
        <el-form-item v-if="form.imageUrl" label="预览">
          <el-image
            :src="form.imageUrl"
            fit="cover"
            style="max-width: 100%; max-height: 160px; border-radius: 6px"
          >
            <template #error>
              <div class="image-error preview-error">图片地址无法加载</div>
            </template>
          </el-image>
        </el-form-item>
        <el-form-item label="按钮文字" prop="buttonText">
          <el-input v-model="form.buttonText" placeholder="默认：知道了" />
        </el-form-item>
        <el-form-item label="弹窗模式" prop="closable">
          <el-radio-group
            v-model="mode"
            @change="handleModeChange"
          >
            <el-radio value="none">不可关闭（每次启动显示，无按钮，只能退出App）</el-radio>
            <el-radio value="once">可关闭（每天最多一次）</el-radio>
            <el-radio value="repeat">可关闭（每次启动都显示）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="是否生效" prop="enabled">
          <el-switch
            v-model="form.enabled"
            :active-value="1"
            :inactive-value="0"
          />
          <span class="input-tip">关闭后该弹窗立即停止下发</span>
        </el-form-item>
        <el-form-item label="生效时间" prop="startTime">
          <div class="time-picker-group">
            <el-date-picker
              v-model="form.startTime"
              type="datetime"
              placeholder="开始时间（选填）"
              value-format="YYYY-MM-DD HH:mm:ss"
            />
            <span class="time-separator">~</span>
            <el-date-picker
              v-model="form.endTime"
              type="datetime"
              placeholder="结束时间（选填）"
              value-format="YYYY-MM-DD HH:mm:ss"
            />
          </div>
          <span class="input-tip">
            两项均可留空：只填开始时间则从该时间起长期生效；只填结束时间则立即生效至该时间
          </span>
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="999" />
          <span class="input-tip">数值越小越先显示</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="submitForm">确定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script lang="ts" setup>
import { ref, reactive, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { Plus } from "@element-plus/icons-vue";
import {
  getDynamicConfigItems,
  addDynamicConfigItem,
  updateDynamicConfigItem,
  type DynamicConfigItem,
} from "@/api/dynamicConfig";

interface PopupEntry {
  id: number;
  title: string;
  content: string;
  imageUrl?: string;
  buttonText?: string;
  closable: number;
  showOncePerDay: number; // closable=1 时生效：1=每天最多一次，0=每次启动都显示
  enabled: number;
  sortOrder: number;
  startTime?: string;
  endTime?: string;
}

const POPUP_DOMAIN = "popup";
const POPUP_KEY = "startup";
const POPUP_ENABLED_KEY = "startup_enabled";

const env = ref("prod");
const configItem = ref<DynamicConfigItem | null>(null);
const popupList = ref<PopupEntry[]>([]);
const loading = ref(false);
const initializing = ref(false);

const startupEnabledItem = ref<DynamicConfigItem | null>(null);
const startupEnabled = ref(true);

const dialogVisible = ref(false);
const dialogTitle = ref("");
const formRef = ref();
const editingIndex = ref<number | null>(null);

const form = reactive<PopupEntry>({
  id: 0,
  title: "",
  content: "",
  imageUrl: "",
  buttonText: "",
  closable: 1,
  showOncePerDay: 1,
  enabled: 1,
  sortOrder: 0,
  startTime: "",
  endTime: "",
});

const mode = ref<"none" | "once" | "repeat">("once");
const handleModeChange = (val: string | number | boolean | undefined) => {
  const v = val as "none" | "once" | "repeat";
  form.closable = v === "none" ? 0 : 1;
  form.showOncePerDay = v === "repeat" ? 0 : 1;
};
const syncModeFromForm = () => {
  mode.value =
    form.closable === 0 ? "none" : form.showOncePerDay === 0 ? "repeat" : "once";
};

const rules = {
  title: [{ required: true, message: "请输入标题", trigger: "blur" }],
  content: [{ required: true, message: "请输入内容", trigger: "blur" }],
};

const fetchConfig = async () => {
  loading.value = true;
  try {
    const res: any = await getDynamicConfigItems({
      env: env.value,
      domain: POPUP_DOMAIN,
    });
    const items: DynamicConfigItem[] = res?.data || [];
    const item =
      items.find((i) => i.itemKey === POPUP_KEY) ??
      items[0] ??
      null;
    configItem.value = item;
    popupList.value = parsePopups(item);
    const enabledItem = items.find((i) => i.itemKey === POPUP_ENABLED_KEY);
    startupEnabledItem.value = enabledItem ?? null;
    startupEnabled.value = parseStartupEnabled(enabledItem ?? null);
  } catch (error) {
    console.error("获取弹窗配置失败:", error);
  } finally {
    loading.value = false;
  }
};

const parseStartupEnabled = (item: DynamicConfigItem | null): boolean => {
  if (!item) return true;
  const v = item.itemValue?.trim().toLowerCase();
  return v !== "false";
};

const handleToggleStartupEnabled = async (val: string | number | boolean) => {
  const itemValue = val ? "true" : "false";
  try {
    if (startupEnabledItem.value) {
      await updateDynamicConfigItem(startupEnabledItem.value.id, {
        itemValue,
        valueType: "BOOLEAN",
      });
    } else {
      const res: any = await addDynamicConfigItem({
        env: env.value,
        versionRange: "*",
        domain: POPUP_DOMAIN,
        itemKey: POPUP_ENABLED_KEY,
        itemValue,
        valueType: "BOOLEAN",
        remark: "App启动弹窗总开关",
      });
      startupEnabledItem.value = res?.data ?? null;
    }
    ElMessage.success(`弹窗总开关已${val ? "开启" : "关闭"}`);
  } catch (error) {
    startupEnabled.value = !val;
    console.error("更新弹窗总开关失败:", error);
  }
};

const parsePopups = (item: DynamicConfigItem | null): PopupEntry[] => {
  if (!item) return [];
  try {
    const parsed = JSON.parse(item.itemValue);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((p) => p && typeof p === "object" && p.title)
      .map((p) => ({
        id: Number(p.id) || Date.now(),
        title: String(p.title ?? ""),
        content: String(p.content ?? ""),
        imageUrl: p.imageUrl ? String(p.imageUrl) : "",
        buttonText: p.buttonText ? String(p.buttonText) : "",
        closable: Number(p.closable) === 0 ? 0 : 1,
        showOncePerDay: Number(p.showOncePerDay) === 0 ? 0 : 1,
        enabled: Number(p.enabled) === 0 ? 0 : 1,
        sortOrder: Number(p.sortOrder) || 0,
        startTime: p.startTime ? String(p.startTime) : "",
        endTime: p.endTime ? String(p.endTime) : "",
      }));
  } catch {
    return [];
  }
};

const savePopups = async (list: PopupEntry[]) => {
  if (!configItem.value) return;
  const itemValue = JSON.stringify(
    list.map((p) => ({
      id: p.id,
      title: p.title,
      content: p.content,
      ...(p.imageUrl ? { imageUrl: p.imageUrl } : {}),
      ...(p.buttonText ? { buttonText: p.buttonText } : {}),
      closable: p.closable,
      showOncePerDay: p.showOncePerDay,
      enabled: p.enabled,
      sortOrder: p.sortOrder,
      ...(p.startTime ? { startTime: p.startTime } : {}),
      ...(p.endTime ? { endTime: p.endTime } : {}),
    })),
  );
  await updateDynamicConfigItem(configItem.value.id, {
    itemValue,
    valueType: "JSON",
  });
  ElMessage.success("保存成功");
  await fetchConfig();
};

const handleInitConfig = async () => {
  initializing.value = true;
  try {
    await addDynamicConfigItem({
      env: env.value,
      versionRange: "*",
      domain: POPUP_DOMAIN,
      itemKey: POPUP_KEY,
      itemValue: "[]",
      valueType: "JSON",
      remark: "App启动弹窗（启动弹窗页面维护）",
    });
    ElMessage.success("初始化成功");
    await fetchConfig();
  } finally {
    initializing.value = false;
  }
};

const handleToggleEnabled = async (val: string | number | boolean) => {
  const enabled = val ? 1 : 0;
  if (!configItem.value) return;
  try {
    await updateDynamicConfigItem(configItem.value.id, { enabled });
    ElMessage.success(enabled === 1 ? "弹窗功能已启用" : "弹窗功能已停用");
    await fetchConfig();
  } catch (error) {
    console.error("更新启用状态失败:", error);
  }
};

const handleToggleActive = async (row: PopupEntry, val: boolean) => {
  const list = popupList.value.map((p) =>
    p.id === row.id ? { ...p, enabled: val ? 1 : 0 } : p,
  );
  try {
    await savePopups(list);
  } catch (error) {
    console.error("更新生效状态失败:", error);
  }
};

const handleAdd = () => {
  dialogTitle.value = "新增弹窗";
  editingIndex.value = null;
  form.id = Date.now();
  form.title = "";
  form.content = "";
  form.imageUrl = "";
  form.buttonText = "";
  form.closable = 1;
  form.showOncePerDay = 1;
  form.enabled = 1;
  form.sortOrder = 0;
  form.startTime = "";
  form.endTime = "";
  syncModeFromForm();
  dialogVisible.value = true;
};

const handleEdit = (row: PopupEntry) => {
  dialogTitle.value = "编辑弹窗";
  editingIndex.value = popupList.value.indexOf(row);
  form.id = row.id;
  form.title = row.title;
  form.content = row.content;
  form.imageUrl = row.imageUrl || "";
  form.buttonText = row.buttonText || "";
  form.closable = row.closable;
  form.showOncePerDay = row.showOncePerDay;
  form.enabled = row.enabled;
  form.sortOrder = row.sortOrder;
  form.startTime = row.startTime || "";
  form.endTime = row.endTime || "";
  syncModeFromForm();
  dialogVisible.value = true;
};

const handleDelete = (row: PopupEntry) => {
  ElMessageBox.confirm("确认删除该弹窗内容吗？", "提示", {
    type: "warning",
  })
    .then(async () => {
      const list = popupList.value.filter((p) => p.id !== row.id);
      await savePopups(list);
    })
    .catch(() => {});
};

const submitForm = async () => {
  if (!formRef.value) return;
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return;
    const entry: PopupEntry = { ...form };
    if (editingIndex.value !== null) {
      popupList.value[editingIndex.value] = entry;
    } else {
      popupList.value.push(entry);
    }
    try {
      await savePopups(popupList.value);
      dialogVisible.value = false;
    } catch (error) {
      console.error("提交失败:", error);
    }
  });
};

const resetForm = () => {
  if (formRef.value) {
    formRef.value.resetFields();
  }
};

onMounted(() => {
  fetchConfig();
});
</script>

<style scoped lang="scss">
.app-popup-list {
  background: #fff;
  padding: 20px;
  border-radius: 4px;

  .action-container {
    margin-bottom: 20px;
    display: flex;
    align-items: center;
    gap: 20px;

    .status-switch {
      display: flex;
      align-items: center;
      gap: 10px;

      .switch-text {
        font-size: 14px;
        color: #606266;
      }
    }
  }

  .tip-alert {
    margin-bottom: 16px;
  }
}

.content-summary {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.text-muted {
  color: #909399;
  font-size: 13px;
}

.time-text {
  font-size: 12px;
  color: #606266;
}

.image-error {
  width: 56px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #909399;
  background: #f5f7fa;
  border-radius: 4px;
}

.preview-error {
  width: 100%;
  height: 60px;
}

.input-tip {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}

.time-picker-group {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;

  .el-date-editor {
    flex: 1;
  }
}

.time-separator {
  color: #909399;
}
</style>

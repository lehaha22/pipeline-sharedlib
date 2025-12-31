package com.healthlink.elb


class AdjustElbPermissions implements Serializable {
    /**
     * 执行ELB后端成员权重调整
     * @param steps   Jenkins steps上下文
     * @param elbConfig Map with keys:
     *   - region:      ELB 区域
     *   - listenerId:  监听器 ID (可选)
     *   - poolId:      后端池 ID
     *   - address:     后端服务器 IP 地址（用于自动解析 memberId）
     *   - weight:      欲设置的新权重
     *   - projectId:   可选，覆盖环境变量中的 PROJECT_ID
     */
    static void execute(def steps, Map elbConfig) {
        String scriptText = steps.libraryResource('elb_adjust.py')

        // 2. 写到 workspace 根目录下
        steps.writeFile file: 'elb_adjust.py', text: scriptText
        // 定义参数映射，value为标志位，key为config字段
        def flagMap = [
            region:     '--region',
            listenerId: '--listener-id',
            poolId:     '--pool-id',
            address:    '--address',
            weight:     '--weight',
            projectId:  '--project-id'
        ]

        // 根据存在的配置动态拼装参数列表
        def args = flagMap.collectMany { configKey, flag ->
            elbConfig[configKey] != null ? [flag, elbConfig[configKey].toString()] : []
        }

        // 拼接并执行命令
        def cmd = "python3 elb_adjust.py ${args.join(' ')}"
        steps.echo "[AdjustElbPermissions] Executing: ${cmd}"
        steps.sh(label: 'Adjust ELB backend weight', script: cmd)
    }
}

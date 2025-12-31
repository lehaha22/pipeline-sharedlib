def call(String imageVersion) {
    return """
apiVersion: v1
kind: Pod
metadata:
  labels:
    app: jenkins-slaves
spec:
  imagePullSecrets:
    - name: docker-secret
  containers:
    - name: mvn
      image: swr.cn-north-4.myhuaweicloud.com/healthlink/mvnd:${imageVersion}
      command: ['cat']
      tty: true
      volumeMounts:
        - name: jenkins-m2
          mountPath: /root/.m2
        - name: settings-config
          mountPath: /etc/settings
    - name: python-ansible
      image: swr.cn-north-4.myhuaweicloud.com/healthlink/python-ansible:3.10-4
      command: ["sleep", "infinity"]
      env:
        - name: CLOUD_SDK_AK
          valueFrom:
            secretKeyRef:
              name: huawei-credentials
              key: ak
        - name: CLOUD_SDK_SK
          valueFrom:
            secretKeyRef:
              name: huawei-credentials
              key: sk
        - name: ANSIBLE_SSH_ARGS
          value: "-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
      volumeMounts:
        - name: ssh-key
          mountPath: /root/.ssh/id_rsa
          subPath: id_rsa
        - name: ansible-config
          mountPath: /etc/ansible/ansible.cfg
          subPath: ansible.cfg
      tty: true
  volumes:
    - name: jenkins-m2
      persistentVolumeClaim:
        claimName: jenkins-agent-csi-disk
    - name: settings-config
      configMap:
        name: settings-config
    - name: ansible-config
      configMap:
        name: ansible-config
    - name: ssh-key
      secret:
        secretName: ssh-key-secret
        defaultMode: 0600
    - name: docker-secret
      secret:
        secretName: docker-secret
        items:
          - key: .dockerconfigjson
            path: config.json
"""
}
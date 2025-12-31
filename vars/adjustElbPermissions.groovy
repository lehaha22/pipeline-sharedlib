import com.healthlink.elb.AdjustElbPermissions
def call(Map params = [:]) {
//     if (!params.containsKey('elbConfig')) {
//         error 'Missing required parameter: elbConfig'
//     }
    AdjustElbPermissions.execute(this, params)
}


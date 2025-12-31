#!/usr/bin/env python
# -*- coding: UTF-8 -*-
'''
@Project ：pipeline-library
@File    ：elb_adjust.py
@IDE     ：PyCharm
@Author  ：le
@Date    ：2025/5/27 17:32
'''

import os
import argparse
from huaweicloudsdkcore.auth.credentials import BasicCredentials
from huaweicloudsdkelb.v3.region.elb_region import ElbRegion
from huaweicloudsdkcore.exceptions import exceptions
from huaweicloudsdkelb.v3 import (
    ElbClient, UpdateMemberRequest, UpdateMemberOption,
    UpdateMemberRequestBody, ListMembersRequest
)


def main():
    parser = argparse.ArgumentParser(description='Adjust ELB backend server weight')
    parser.add_argument('--region',      required=True, help='ELB region')
    parser.add_argument('--listener-id', required=True, help='Listener ID')
    parser.add_argument('--pool-id',     required=True, help='Pool ID')
    parser.add_argument('--address',     required=True, help='Backend member address (IP)')
    parser.add_argument('--weight',      type=int, required=True, help='New weight for the member')
    parser.add_argument('--project-id',  required=True, help='Project ID (must be passed explicitly)')
    args = parser.parse_args()

    # Credentials from environment variables
    ak = os.getenv('CLOUD_SDK_AK')
    sk = os.getenv('CLOUD_SDK_SK')

    if not (ak and sk):
        raise RuntimeError('Missing Huawei Cloud AK/SK credentials from ENV')

    creds = BasicCredentials(ak, sk, args.project_id)
    client = ElbClient.new_builder() \
        .with_credentials(creds) \
        .with_region(ElbRegion.value_of(args.region)) \
        .build()

    try:
        # 先查 pool 里的成员
        list_req = ListMembersRequest(pool_id=args.pool_id)
        members_resp = client.list_members(list_req)

        member_id = None
        for m in members_resp.members:
            if m.address == args.address:
                member_id = m.id
                break

        if not member_id:
            raise RuntimeError(f"No member found with address {args.address} in pool {args.pool_id}")

        # 更新成员权重
        req = UpdateMemberRequest(pool_id=args.pool_id, member_id=member_id)
        option = UpdateMemberOption(weight=args.weight)
        req.body = UpdateMemberRequestBody(member=option)

        client.update_member(req)
        print(f"Successfully updated member {member_id} (address {args.address}) weight to {args.weight}")

        # 校验状态是否与权重匹配：weight>0 -> ONLINE，weight==0 -> OFFLINE
        expected_status = 'ONLINE' if args.weight and int(args.weight) > 0 else 'OFFLINE'

        import time
        deadline = time.time() + 90
        last_status = None
        while time.time() < deadline:
            check_req = ListMembersRequest(pool_id=args.pool_id)
            check_resp = client.list_members(check_req)
            found = None
            for m in check_resp.members or []:
                if m.id == member_id:
                    found = m
                    break
            if found:
                last_status = getattr(found, 'operating_status', None)
                if last_status == expected_status:
                    print(f"Member {member_id} status matched expected: {expected_status}")
                    print(f"RESULT: address={args.address}, weight={args.weight}, status={last_status}")
                    return
            time.sleep(3)

        # 超时未匹配，返回当前状态
        print(f"WARNING: Expected status {expected_status} not reached in time. Current: {last_status}")
        print(f"RESULT: address={args.address}, weight={args.weight}, status={last_status}")
        exit(6)




    except exceptions.ClientRequestException as e:
        print(f"Error {e.status_code}: {e.error_msg}")
        exit(1)


if __name__ == '__main__':
    main()

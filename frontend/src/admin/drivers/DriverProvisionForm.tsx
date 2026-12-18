import { useMutation, useQueryClient } from '@tanstack/react-query'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { conflictMessage, Message } from '../shared'
import { driversApi } from './api'
import type { ProvisionDriver } from './contracts'
import { driverKeys } from './queryKeys'

const schema = z.object({ userId: z.string().uuid('Select a valid record.') })

export function DriverProvisionForm() {
  const client = useQueryClient()
  const { handleSubmit, register, reset, formState: { errors } } = useForm<ProvisionDriver>({
    resolver: zodResolver(schema), defaultValues: { userId: '' },
  })
  const provision = useMutation({
    mutationFn: (input: ProvisionDriver) => driversApi.provision(input),
    onSuccess: async () => {
      reset()
      await client.invalidateQueries({ queryKey: driverKeys.lists })
    },
  })

  return (
    <form className="admin-form-card" onSubmit={handleSubmit((value) => provision.mutate(value))} noValidate>
      <h2>Provision Driver</h2>
      <p>The user must already be active and have the Driver role.</p>
      <label>User ID
        <input {...register('userId')} disabled={provision.isPending} aria-invalid={Boolean(errors.userId)}
          aria-describedby={errors.userId ? 'driver-user-error' : undefined} />
      </label>
      {errors.userId && <span id="driver-user-error" className="field-error">{errors.userId.message}</span>}
      <button className="admin-primary" disabled={provision.isPending}>Provision profile</button>
      {provision.isSuccess && <Message success>Driver profile provisioned after server confirmation.</Message>}
      {provision.isError && <Message>{conflictMessage(provision.error, 'Driver provisioning failed. Confirm the user is active and already has the Driver role.')}</Message>}
    </form>
  )
}
